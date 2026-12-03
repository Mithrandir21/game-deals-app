// Per-game public signals for the app's rows: POST https://gamedeals.bam.pm/api/signals/v1 with {"ids": [...]}.
//
// For each game the Worker keeps one row in the D1 database (binding SIGNALS_DB), refreshed from IsThereAnyDeal at
// most once a day: the deepest discount in each of the last 104 weeks (from the US price history; discounts are
// almost always the same percentage in every region), the review score, player counts, how many ITAD users
// waitlist and own the game, and what the game is (its Steam tags, developer, release year and Steam app id, which
// the app uses to look up a description). Every app user's rows read from this one copy, so a game costs ITAD two calls a day no
// matter how many phones show it. That is what keeps the shared ITAD allowance from running out as installs grow.
//
// Privacy: the database holds public game data only, keyed by game id. The ids a phone asks about (which can be its
// waitlist) are used for this one response and never stored or logged; request logs stay off (wrangler.toml).
//
// Each game's US history is read in full once: ITAD's `since` returns only later changes, so a deal a store was already
// running when the 104 weeks began would otherwise be missed. The row then keeps every store's discount at the start of
// its weeks (historyBoundary, never sent to phones), and each refresh asks only for the changes after that.
//
// The response never waits on ITAD. Games without a row yet come back in "pending" and are fetched in the background
// (at most MAX_REFRESH_PER_REQUEST per request); the app asks again later. Stale rows are served while they refresh.
//
// Each game also carries Valve's device ratings (`devices`) once the Worker's timer has fetched them from Steam; see
// device-ratings.mjs. They are kept in their own columns, so a signals refresh never wipes them.

import { ITAD } from "./share-routes.mjs";
import { admitted, budgetFor, spend, tooManyRequests } from "./upstream-limits.mjs";
import { servedRatings } from "./device-ratings.mjs";

export const SIGNALS_PATH = "/api/signals/v1";
export const MAX_IDS = 50;
export const WEEKS = 104;
export const REFRESH_AFTER_MS = 24 * 60 * 60 * 1000;
// A refresh that hasn't finished in this time (the Worker died, or ITAD failed) may be claimed again. A failed refresh
// keeps its claim until then, which spaces out retries while ITAD is down or limiting us.
export const CLAIM_TIMEOUT_MS = 10 * 60 * 1000;
// Each refresh parses up to two years of ITAD price history in the request's CPU time. On Workers Free a request gets
// about 10 ms, and ten refreshes in one request measured up to 64 ms live (2026-11-24); three keeps a request near the
// budget. Rows still fill quickly, because every phone's request refreshes a few.
export const MAX_REFRESH_PER_REQUEST = 3;
// ITAD's tags are Steam's player tags, most votes first. The app skips the vague ones and shows three, so keep a few.
export const MAX_TAGS = 10;
const MAX_TEXT = 60;
const HISTORY_COUNTRY = "US";
// Info and history.
const CALLS_PER_REFRESH = 2;
// The `since` for a game's first read: earlier than anything ITAD has, so the whole history comes back.
const FULL_HISTORY_SINCE = Date.parse("2000-01-01T00:00:00Z");
// A history bigger than this isn't read: its weeks are left out rather than guessed. The biggest full histories seen
// (2026-12-01) were about 1 MB, which took 6 to 9 ms to parse on a desktop.
export const MAX_HISTORY_BYTES = 2_000_000;
// How much history one request parses, for the Workers Free CPU budget. The first history a request reads is always
// parsed; a later one that would go over waits for its claim to time out, and a later request reads it.
export const HISTORY_BYTES_PER_REQUEST = 1_200_000;
const WEEK_MS = 7 * 24 * 60 * 60 * 1000;
const GAME_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;

/** True when this Worker should answer [pathname] through [handleSignalsRequest]. */
export function isSignalsRoute(pathname) {
  return pathname === SIGNALS_PATH;
}

/**
 * @param {Request} request
 * @param {{ ITAD_API_KEY?: string, SIGNALS_DB?: D1Database }} env
 * @param {{ waitUntil?: (p: Promise<unknown>) => void }} [ctx]
 * @param {{ fetch?: typeof fetch, now?: () => number }} [deps] injected in tests
 */
export async function handleSignalsRequest(request, env, ctx, deps = {}) {
  if (request.method !== "POST") {
    return new Response("Method not allowed", { status: 405, headers: { allow: "POST", ...NO_STORE } });
  }
  if (!env.SIGNALS_DB || !env.ITAD_API_KEY) return jsonResponse({ error: "not configured" }, 503);
  let ids;
  try {
    ids = parseIds(await request.json());
  } catch {
    ids = null;
  }
  if (ids === null) return jsonResponse({ error: `send {"ids": [...]} with 1 to ${MAX_IDS} ITAD game ids` }, 400);
  // Per caller, before any database work.
  if (!(await admitted(env, request, "signals"))) return tooManyRequests();

  const now = (deps.now ?? Date.now)();
  const store = d1Store(env.SIGNALS_DB);
  let rows;
  try {
    rows = await store.read(ids);
  } catch {
    return jsonResponse({ error: "unavailable" }, 503);
  }

  const games = {};
  const boundaries = new Map();
  const pending = [];
  const missing = [];
  const stale = [];
  for (const id of ids) {
    const row = rows.get(id);
    const data = row?.data ? JSON.parse(row.data) : null;
    // Being refreshed by another request (or held back after a failed refresh): not a candidate here, so it can't
    // take a refresh slot from a game that can be refreshed.
    const claimed = typeof row?.claimed_at === "number" && row.claimed_at > now - CLAIM_TIMEOUT_MS;
    if (data === null) {
      pending.push(id);
      if (!claimed) missing.push(id);
      continue;
    }
    // A game ITAD doesn't know is remembered as such for a day, and simply left out. The stores' state at the start of
    // the weeks is only for the next refresh.
    if (!data.unknown) {
      const { historyBoundary, ...served } = data;
      const devices = servedRatings(row.devices, data);
      games[id] = devices ? { ...served, devices } : served;
    }
    if (now - row.updated_at >= REFRESH_AFTER_MS && !claimed) stale.push(id);
    boundaries.set(id, data.historyBoundary ?? null);
  }

  // Missing games first: a stale row still has something to show.
  const wanted = [...missing, ...stale].slice(0, MAX_REFRESH_PER_REQUEST);
  if (wanted.length > 0) {
    const budget = budgetFor(env, deps, () => store.prune(now));
    const refresh = refreshGames(store, budget, deps.fetch ?? fetch, env.ITAD_API_KEY, wanted, now, boundaries).catch(() => {});
    if (ctx?.waitUntil) ctx.waitUntil(refresh); else await refresh;
  }
  return jsonResponse({ games, pending }, 200);
}

/** The request's ids, lower-cased and de-duplicated, or null unless it is {"ids": [1..MAX_IDS ITAD ids]}. */
export function parseIds(body) {
  if (!body || !Array.isArray(body.ids) || body.ids.length === 0 || body.ids.length > MAX_IDS) return null;
  const ids = [];
  for (const raw of body.ids) {
    if (typeof raw !== "string") return null;
    const id = raw.toLowerCase();
    if (!GAME_ID.test(id)) return null;
    if (!ids.includes(id)) ids.push(id);
  }
  return ids;
}

/**
 * Claims each of [ids] for refresh (skipping ones another request is already refreshing), then refreshes them. Each game
 * first takes its two ITAD calls from the Worker's shared cap: one that can't waits for a later request, and gets no row,
 * so made-up ids can't grow the database faster than the cap allows. [boundaries] holds each stored row's state at the
 * start of its weeks, for an incremental history read.
 */
async function refreshGames(store, budget, fetchImpl, apiKey, ids, now, boundaries) {
  const allowed = [];
  for (const id of ids) {
    if (!(await spend(budget, "signals", CALLS_PER_REFRESH, now))) break;
    allowed.push(id);
  }
  if (allowed.length === 0) return;
  const claimed = await store.claim(allowed, now);
  const parsing = { left: HISTORY_BYTES_PER_REQUEST, used: false };
  await Promise.all(claimed.map(async (id) => {
    let data;
    try {
      data = await loadSignals(fetchImpl, apiKey, id, now, boundaries.get(id) ?? null, parsing);
    } catch {
      return; // Keep the claim: the game is retried once it times out.
    }
    await store.save(id, data, now);
  }));
}

/**
 * One game's signals from ITAD (two calls), `{ unknown: true }` when ITAD doesn't know it. Throws on failures, and when
 * [budget] (the request's parsing allowance) can't take this history; either way the game is tried again later.
 * [previousBoundary] is the stored row's state at the start of its weeks: with it, only later changes are read.
 */
export async function loadSignals(fetchImpl, apiKey, id, now, previousBoundary = null, budget = null) {
  const headers = { "ITAD-API-Key": apiKey, accept: "application/json" };
  const boundary = usableBoundary(previousBoundary, now - WEEKS * WEEK_MS);
  // Whole seconds, rounded down: ITAD refuses a `since` with milliseconds ("Invalid 'since' format"). Changes up to the
  // boundary that come back again are skipped by the calculation.
  const since = new Date(Math.floor((boundary?.at ?? FULL_HISTORY_SINCE) / 1000) * 1000).toISOString().replace(/\.\d+Z$/, "Z");
  const [infoResponse, historyResponse] = await Promise.all([
    fetchImpl(`${ITAD}/games/info/v2?id=${id}`, { headers }),
    fetchImpl(`${ITAD}/games/history/v2?id=${id}&country=${HISTORY_COUNTRY}&since=${encodeURIComponent(since)}`, { headers }),
  ]);
  if (infoResponse.status === 400 || infoResponse.status === 404) return { unknown: true };
  if (!infoResponse.ok) throw new Error(`ITAD info ${infoResponse.status}`);
  if (!historyResponse.ok) throw new Error(`ITAD history ${historyResponse.status}`);
  const info = await infoResponse.json();
  const body = await readCapped(historyResponse, MAX_HISTORY_BYTES);
  if (body !== null && budget !== null) {
    if (budget.used && body.length > budget.left) throw new Error("this request's history allowance is spent");
    budget.used = true;
    budget.left -= body.length;
  }
  const history = body === null ? null : JSON.parse(body);
  // Anything but a list can't say which weeks had a sale. Reading it as "no sales" would make the next sale look like
  // the deepest in two years, so the weeks are left out and the app makes no claim about them. The same goes for a
  // history too big to read.
  return toSignals(info, Array.isArray(history) ? history : null, now, boundary);
}

/**
 * The stored shape of one game's signals; phones get it without historyBoundary. [history] is ITAD's price changes, or
 * null when they couldn't be read; [boundary] is the stores' state at the time [history] starts after, if it is partial.
 */
export function toSignals(info, history, now, boundary = null) {
  const review = pickReview(info?.reviews);
  const players = info?.players;
  const stats = info?.stats;
  const weeks = history === null ? null : weeklyHistory(history, now, boundary);
  return {
    updated: now,
    weeklyMaxCut: weeks?.cuts ?? [],
    // An unreadable history keeps the old state, which still holds for its own time.
    historyBoundary: weeks?.boundary ?? boundary,
    review,
    players: players && typeof players === "object"
      ? { recent: int(players.recent), day: int(players.day), week: int(players.week), peak: int(players.peak) }
      : null,
    waitlisted: int(stats?.waitlisted),
    collected: int(stats?.collected),
    rank: int(stats?.rank),
    tags: Array.isArray(info?.tags) ? info.tags.map(text).filter((tag) => tag !== null).slice(0, MAX_TAGS) : [],
    developer: Array.isArray(info?.developers) ? info.developers.map((d) => text(d?.name)).find((n) => n !== null) ?? null : null,
    releaseYear: releaseYear(info?.releaseDate),
    steamAppId: int(info?.appid),
  };
}

/** A short trimmed string, or null for anything else. */
function text(value) {
  if (typeof value !== "string") return null;
  const trimmed = value.trim();
  return trimmed.length > 0 && trimmed.length <= MAX_TEXT ? trimmed : null;
}

/** The year of ITAD's "2020-09-17" release date, or null. */
function releaseYear(date) {
  const match = typeof date === "string" ? /^(\d{4})-\d{2}-\d{2}/.exec(date) : null;
  return match ? Number(match[1]) : null;
}

/** Steam's review when ITAD has one (most players read that one), else the first with a score. */
function pickReview(reviews) {
  if (!Array.isArray(reviews)) return null;
  const scored = reviews.filter((r) => r && typeof r.score === "number" && typeof r.source === "string");
  const review = scored.find((r) => r.source === "Steam") ?? scored[0];
  return review ? { score: review.score, count: int(review.count), source: review.source } : null;
}

function int(value) {
  return typeof value === "number" && Number.isFinite(value) ? Math.round(value) : null;
}

/** The deepest discount in each of the last [weeks] weeks, oldest first; see [weeklyHistory]. */
export function weeklyMaxCuts(history, now, weeks = WEEKS, boundary = null) {
  return weeklyHistory(history, now, boundary, weeks).cuts;
}

/**
 * The deepest discount (0–100) on offer at any store during each of the last [weeks] weeks, oldest first, with the last
 * week ending at [now]; and each store's discount when those weeks began, for the next refresh to start from.
 *
 * ITAD's history is a log of price changes per store, so each store's discount holds from one of its entries until its
 * next one (an entry without a deal means the store stopped selling the game). [history] is either the whole log or the
 * changes after [boundary], which holds every store's discount at [boundary].at.
 *
 * ITAD never closes out a deal at a store it stopped tracking, so a store with no change inside the weeks is left out:
 * what it last said may be years stale (GTA V still shows 54% off at a store gone since 2018). A store that did change
 * says, by its earlier entry, what it was offering when the weeks began.
 */
export function weeklyHistory(history, now, boundary = null, weeks = WEEKS) {
  const cuts = new Array(weeks).fill(0);
  const start = now - weeks * WEEK_MS;
  // Per store: its last change at or before [start] (all that matters of the years before), then its changes after.
  const atStart = new Map();
  const after = new Map();
  if (boundary) for (const [shop, cut] of Object.entries(boundary.shops)) atStart.set(shop, { at: boundary.at, cut });
  for (const entry of history) {
    const at = Date.parse(entry?.timestamp);
    const shop = entry?.shop?.id;
    if (!Number.isFinite(at) || shop === undefined || shop === null) continue;
    if (boundary && at <= boundary.at) continue; // already part of the boundary's state
    const cut = typeof entry.deal?.cut === "number" ? Math.max(0, Math.min(100, Math.round(entry.deal.cut))) : 0;
    const key = String(shop);
    if (at <= start) {
      const known = atStart.get(key);
      if (!known || at >= known.at) atStart.set(key, { at, cut });
      continue;
    }
    let changes = after.get(key);
    if (!changes) after.set(key, changes = []);
    changes.push({ at, cut });
  }
  const nextBoundary = {};
  for (const [shop, later] of after) {
    later.sort((a, b) => a.at - b.at);
    const first = atStart.get(shop);
    const changes = first ? [first, ...later] : later;
    changes.forEach((change, i) => {
      if (change.cut === 0) return;
      const from = Math.max(change.at, start);
      const until = Math.min(i + 1 < changes.length ? changes[i + 1].at : now, now);
      if (until <= from) return;
      const firstWeek = Math.floor((from - start) / WEEK_MS);
      // A sale ending exactly on a week boundary doesn't reach into the next week.
      const lastWeek = Math.min(weeks - 1, Math.ceil((until - start) / WEEK_MS) - 1);
      for (let w = Math.max(0, firstWeek); w <= lastWeek; w++) cuts[w] = Math.max(cuts[w], change.cut);
    });
    if (first && first.cut > 0) nextBoundary[shop] = first.cut;
  }
  return { cuts, boundary: { at: start, shops: nextBoundary } };
}

/** A stored boundary that can start this refresh's weeks (it is no later than [start]), cleaned; else null. */
function usableBoundary(boundary, start) {
  if (!boundary || typeof boundary !== "object" || !Number.isFinite(boundary.at) || boundary.at > start) return null;
  if (!boundary.shops || typeof boundary.shops !== "object") return null;
  const shops = {};
  for (const [shop, cut] of Object.entries(boundary.shops)) {
    if (typeof cut === "number" && cut > 0 && cut <= 100) shops[shop] = Math.round(cut);
  }
  return { at: boundary.at, shops };
}

/** [response]'s body as text, or null once it passes [maxBytes] (the rest isn't downloaded). */
async function readCapped(response, maxBytes) {
  const declared = Number(response.headers.get("content-length"));
  if (Number.isFinite(declared) && declared > maxBytes) {
    await response.body?.cancel();
    return null;
  }
  if (!response.body) return "";
  const reader = response.body.getReader();
  const decoder = new TextDecoder();
  let text = "";
  let size = 0;
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    size += value.byteLength;
    if (size > maxBytes) {
      await reader.cancel();
      return null;
    }
    text += decoder.decode(value, { stream: true });
  }
  return text + decoder.decode();
}

// ---------------------------------------------------------------- storage

/** The D1 queries, kept together so the tests can run them against SQLite. */
export function d1Store(db) {
  return {
    /** id → { data, updated_at, claimed_at, devices } for the rows that exist. */
    async read(ids) {
      const placeholders = ids.map(() => "?").join(", ");
      const { results } = await db.prepare(`SELECT id, data, updated_at, claimed_at, devices FROM game_signals WHERE id IN (${placeholders})`)
        .bind(...ids).all();
      return new Map(results.map((row) => [row.id, row]));
    },
    /**
     * Marks [ids] as being refreshed; returns the ones this request now owns: not claimed by another request, and
     * still stale (another request may have refreshed one since this one read it).
     */
    async claim(ids, now) {
      const statements = ids.map((id) => db.prepare(
        `INSERT INTO game_signals (id, claimed_at) VALUES (?1, ?2)
         ON CONFLICT(id) DO UPDATE SET claimed_at = excluded.claimed_at
         WHERE (game_signals.claimed_at IS NULL OR game_signals.claimed_at <= ?3)
           AND (game_signals.updated_at IS NULL OR game_signals.updated_at <= ?4)`,
      ).bind(id, now, now - CLAIM_TIMEOUT_MS, now - REFRESH_AFTER_MS));
      const results = await db.batch(statements);
      return ids.filter((_, i) => (results[i]?.meta?.changes ?? 0) > 0);
    },
    /**
     * Stores a refreshed row and releases its claim, if this request still holds it: the claim is the [now] it was made
     * with. A refresh that outlived its claim must not overwrite a newer one another request saved since.
     */
    async save(id, data, now) {
      await db.prepare("UPDATE game_signals SET data = ?1, updated_at = ?2, claimed_at = NULL WHERE id = ?3 AND claimed_at = ?2")
        .bind(JSON.stringify(data), now, id).run();
    },
    /**
     * Drops rows that only made-up or mistyped ids leave behind: ids ITAD didn't know two days ago, and claims whose
     * refresh never landed a day on. Real games keep their rows. Runs when a request starts a new budget window.
     */
    async prune(now) {
      await db.prepare(
        `DELETE FROM game_signals WHERE (data IS NULL AND claimed_at < ?1) OR (data = '{"unknown":true}' AND updated_at < ?2)`,
      ).bind(now - 24 * 60 * 60 * 1000, now - 2 * 24 * 60 * 60 * 1000).run();
    },
  };
}

// ---------------------------------------------------------------- responses

const NO_STORE = { "cache-control": "private, no-store" };

function jsonResponse(body, status) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "x-content-type-options": "nosniff", ...NO_STORE },
  });
}
