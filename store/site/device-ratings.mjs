// Valve's device ratings for the app's "Steam Deck and Linux" feature: how well each game runs on the Steam Deck, on
// SteamOS (other handhelds and Linux PCs), on the Steam Machine and on the Steam Frame, whether it has a native Linux
// build and a Mac version, and Valve's checks behind the Deck rating (for the game page).
//
// These come straight from Steam, an exception to the "game data from ITAD only" rule (Bam, 2026-12-03). They are
// fetched on a timer (the Worker's cron trigger, see wrangler.toml), never while a phone waits, and only for games
// already in the signals database (signals-routes.mjs). Each row keeps them beside its ITAD signals:
// - `devices`: the ratings, refreshed about weekly in batches of up to BATCH_SIZE games per Steam call;
// - `checks`: Valve's Deck checks, refreshed about weekly, CHECKS_PER_RUN games per run.
// A failed Steam call writes nothing, so the last good values stay. Nothing is fetched unless the `device_ratings`
// switch in the FLAGS namespace is on, so Steam calls can be stopped without a deploy.
//
// Phones get the ratings inside their signals (signals-routes.mjs) and a game's checks from GET
// /api/device-checks/v1?id=<ITAD id>, which only reads the database.
//
// Privacy: no user data is involved. The timer picks games by how old their ratings are, not by who asked about them.

import { validFlags, FLAGS_KEY } from "./flags-routes.mjs";
import { admitted, budgetFor, spend, tooManyRequests } from "./upstream-limits.mjs";

export const DEVICE_CHECKS_PATH = "/api/device-checks/v1";
export const DEVICE_SWITCH = "device_ratings";
export const DEVICE_REFRESH_MS = 7 * 24 * 60 * 60 * 1000;
// Steam answered a 204-game batch from Cloudflare in 70 to 450 ms with about 200 KB (probe, 2026-12-03). Half that keeps
// the JSON parse well inside the Workers Free CPU budget.
export const BATCH_SIZE = 100;
// One Steam call per game; with the hourly timer that is about 3,400 games a week.
export const CHECKS_PER_RUN = 20;
export const STEAM_ITEMS_URL = "https://api.steampowered.com/IStoreBrowseService/GetItems/v1/";
export const STEAM_REPORT_URL = "https://store.steampowered.com/saleaction/ajaxgetdeckappcompatibilityreport";
const USER_AGENT = "GameDeals/1.0 (+https://gamedeals.bam.pm)";
const GAME_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const TOKEN = /^#SteamDeckVerified_TestResult_([A-Za-z0-9_]{1,80})$/;
const MAX_CHECKS = 12;
// Steam's item type for DLC; its rating comes from the game it belongs to.
const DLC_TYPE = 4;

// ---------------------------------------------------------------- the timer

/**
 * One timer run: rates the games whose ratings are missing, out of date or for another Steam app, then fetches Deck
 * checks for rated games that need them. Never throws. Returns what it did, for tests and the README's manual run.
 *
 * @param {{ SIGNALS_DB?: D1Database, FLAGS?: KVNamespace }} env
 * @param {{ fetch?: typeof fetch, now?: () => number, budget?: unknown }} [deps] injected in tests
 */
export async function refreshDeviceRatings(env, deps = {}) {
  if (!env.SIGNALS_DB) return { skipped: "no database" };
  if (!(await switchOn(env))) return { skipped: "switched off" };
  const now = (deps.now ?? Date.now)();
  const fetchImpl = deps.fetch ?? fetch;
  const store = deviceStore(env.SIGNALS_DB);
  const budget = budgetFor(env, deps);
  const result = { rated: 0, checked: 0 };
  try {
    result.rated = await rateGames(store, budget, fetchImpl, now);
  } catch {
    // Steam or the database failed: the old ratings stay, and the next run tries again.
  }
  try {
    result.checked = await checkGames(store, budget, fetchImpl, now);
  } catch {
    // As above.
  }
  return result;
}

async function rateGames(store, budget, fetchImpl, now) {
  const due = await store.dueForRatings(now - DEVICE_REFRESH_MS, BATCH_SIZE);
  if (due.length === 0) return 0;
  if (!(await spend(budget, "steam", 1, now))) return 0;
  const items = await fetchItems(fetchImpl, [...new Set(due.map((row) => row.app))]);
  if (items === null) return 0;
  // DLC is rated by the game it belongs to, which usually isn't in this batch.
  const parents = [...new Set([...items.values()].map(parentOf).filter((app) => app !== null && !items.has(app)))];
  if (parents.length > 0 && (await spend(budget, "steam", 1, now))) {
    const parentItems = await fetchItems(fetchImpl, parents);
    if (parentItems !== null) for (const [app, item] of parentItems) items.set(app, item);
  }
  const updates = due.map((row) => ({ id: row.id, devices: ratingsFor(row.app, items) }));
  await store.saveRatings(updates, now);
  return updates.length;
}

async function checkGames(store, budget, fetchImpl, now) {
  const due = await store.dueForChecks(now - DEVICE_REFRESH_MS, CHECKS_PER_RUN);
  let checked = 0;
  for (const row of due) {
    if (!(await spend(budget, "steam", 1, now))) break;
    const checks = await fetchChecks(fetchImpl, row.app);
    if (checks === null) continue; // Failed: tried again next run.
    await store.saveChecks(row.id, checks, now);
    checked++;
  }
  return checked;
}

/** True when the `device_ratings` switch is on. Missing, unreadable or invalid counts as off. */
export async function switchOn(env) {
  try {
    const stored = env.FLAGS ? await env.FLAGS.get(FLAGS_KEY) : null;
    if (stored == null) return false;
    const value = validFlags(stored).flags[DEVICE_SWITCH];
    return value === true || (typeof value === "object" && value?.enabled === true);
  } catch {
    return false;
  }
}

// ---------------------------------------------------------------- Steam

/** Steam's items for [apps] (app id → item), or null when the call failed. Apps Steam doesn't list are absent. */
async function fetchItems(fetchImpl, apps) {
  const input = {
    ids: apps.map((appid) => ({ appid })),
    context: { language: "english", country_code: "US", steam_realm: 1 },
    data_request: { include_platforms: true },
  };
  try {
    const response = await fetchImpl(`${STEAM_ITEMS_URL}?input_json=${encodeURIComponent(JSON.stringify(input))}`, {
      headers: { "user-agent": USER_AGENT, accept: "application/json" },
    });
    if (!response.ok) return null;
    const items = (await response.json())?.response?.store_items;
    if (!Array.isArray(items)) return null;
    const byApp = new Map();
    for (const item of items) {
      const app = int(item?.appid ?? item?.id);
      if (app !== null) byApp.set(app, item);
    }
    return byApp;
  } catch {
    return null;
  }
}

/** The app id a DLC item belongs to, or null for anything else. */
function parentOf(item) {
  if (item?.type !== DLC_TYPE) return null;
  return int(item?.related_items?.parent_appid);
}

/**
 * The stored ratings for [app]: Valve's codes (0 = not tested, 1 = Unsupported, 2 = Playable, or for SteamOS its top
 * tier "Compatible", 3 = Verified) for each device, the native Linux build, the Mac version, and for DLC the game whose
 * ratings these are (the Mac version is the DLC's own: a game can have one its DLC lacks). An app Steam didn't list, or listed without ratings, is "not tested" everywhere. [app] is kept so a row whose
 * Steam app changes is rated again.
 */
export function ratingsFor(app, items) {
  const item = items.get(app);
  const parent = parentOf(item);
  const rated = parent !== null && items.has(parent) ? items.get(parent) : item;
  const platforms = rated?.success === 1 ? rated.platforms : null;
  return {
    app,
    deck: category(platforms?.steam_deck_compat_category),
    steamOs: category(platforms?.steam_os_compat_category),
    machine: category(platforms?.steam_machine_compat_category),
    frame: category(platforms?.steam_frame_compat_category),
    linux: platforms?.steamos_linux === true,
    mac: item?.success === 1 && item.platforms?.mac === true,
    baseGame: rated !== item ? parent : null,
  };
}

function category(value) {
  return value === 1 || value === 2 || value === 3 ? value : 0;
}

/**
 * Valve's Deck checks for [app]: `{ items: [{ token, type }] }`, where token is the check's name without Steam's prefix
 * (e.g. "DefaultConfigurationIsPerformant") and type is Steam's display type (as seen: 4 passed, 3 note, 2 failed,
 * 1 info). Null when the call failed.
 */
async function fetchChecks(fetchImpl, app) {
  try {
    const response = await fetchImpl(`${STEAM_REPORT_URL}?nAppID=${app}&l=english`, {
      headers: { "user-agent": USER_AGENT, accept: "application/json" },
    });
    if (!response.ok) return null;
    const body = await response.json();
    if (body?.success !== 1) return null;
    return { items: checksFrom(body?.results?.resolved_items) };
  } catch {
    return null;
  }
}

/** The Deck checks out of a report's `resolved_items`, unknown shapes left out. */
export function checksFrom(resolved) {
  if (!Array.isArray(resolved)) return [];
  const items = [];
  for (const entry of resolved) {
    const match = typeof entry?.loc_token === "string" ? TOKEN.exec(entry.loc_token) : null;
    const type = int(entry?.display_type);
    if (match && type !== null && type >= 0 && type <= 9) items.push({ token: match[1], type });
    if (items.length === MAX_CHECKS) break;
  }
  return items;
}

function int(value) {
  return typeof value === "number" && Number.isFinite(value) ? Math.round(value) : null;
}

// ---------------------------------------------------------------- what phones get

/**
 * The ratings a phone gets for a row, or null when there are none yet or they are for another Steam app than the
 * row's signals name (ITAD changed it, and the next timer run re-rates it).
 */
export function servedRatings(devicesJson, signals) {
  if (typeof devicesJson !== "string") return null;
  let devices;
  try {
    devices = JSON.parse(devicesJson);
  } catch {
    return null;
  }
  if (!devices || devices.app !== signals?.steamAppId) return null;
  const { app, baseGame, ...ratings } = devices;
  return { ...ratings, baseGame: baseGame !== null && baseGame !== undefined };
}

export function isDeviceChecksRoute(pathname) {
  return pathname === DEVICE_CHECKS_PATH;
}

/**
 * GET /api/device-checks/v1?id=<ITAD id>: `{ items: [{ token, type }], baseGame }` for a game the timer has checked;
 * 404 for one it hasn't (or a game ITAD has no Steam app for). Reads the database only; never calls Steam.
 */
export async function handleDeviceChecksRequest(request, env) {
  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response("Method not allowed", { status: 405, headers: { allow: "GET, HEAD" } });
  }
  if (!env.SIGNALS_DB) return json({ error: "not configured" }, 503, NO_STORE);
  const id = new URL(request.url).searchParams.get("id")?.toLowerCase() ?? "";
  if (!GAME_ID.test(id)) return json({ error: "send ?id=<ITAD game id>" }, 400, NO_STORE);
  if (!(await admitted(env, request, "device-checks"))) return tooManyRequests();
  let row;
  try {
    row = await deviceStore(env.SIGNALS_DB).checksFor(id);
  } catch {
    return json({ error: "unavailable" }, 503, NO_STORE);
  }
  let checks = null;
  let devices = null;
  try {
    checks = row?.checks ? JSON.parse(row.checks) : null;
    devices = row?.devices ? JSON.parse(row.devices) : null;
  } catch {
    checks = null;
  }
  if (!checks || !Array.isArray(checks.items)) return json({ error: "not checked" }, 404, SHORT_CACHE);
  return json({ items: checks.items, baseGame: devices?.baseGame != null }, 200, PUBLIC_CACHE);
}

// ---------------------------------------------------------------- storage

/** The D1 queries, kept together so the tests can run them against SQLite. */
export function deviceStore(db) {
  return {
    /**
     * Up to [limit] games with a Steam app whose ratings are missing, older than [before], for another app, or saved before
     * they carried the Mac version, never-rated first: `[{ id, app }]`.
     */
    async dueForRatings(before, limit) {
      const { results } = await db.prepare(
        `SELECT id, json_extract(data, '$.steamAppId') AS app FROM game_signals
         WHERE data IS NOT NULL AND json_extract(data, '$.steamAppId') IS NOT NULL
           AND (devices_at IS NULL OR devices_at <= ?1
                OR json_extract(devices, '$.app') IS NOT json_extract(data, '$.steamAppId')
                OR json_extract(devices, '$.mac') IS NULL)
         ORDER BY devices_at IS NOT NULL, devices_at
         LIMIT ?2`,
      ).bind(before, limit).all();
      return results.filter((row) => Number.isInteger(row.app) && row.app > 0);
    },
    async saveRatings(updates, now) {
      if (updates.length === 0) return;
      await db.batch(updates.map(({ id, devices }) =>
        db.prepare("UPDATE game_signals SET devices = ?1, devices_at = ?2 WHERE id = ?3").bind(JSON.stringify(devices), now, id)));
    },
    /**
     * Up to [limit] games rated on the Deck (an untested game has no checks) whose checks are missing or older than
     * [before], never-checked first: `[{ id, app }]`, where app is the base game's for DLC.
     */
    async dueForChecks(before, limit) {
      const { results } = await db.prepare(
        `SELECT id, COALESCE(json_extract(devices, '$.baseGame'), json_extract(devices, '$.app')) AS app FROM game_signals
         WHERE devices IS NOT NULL AND json_extract(devices, '$.deck') > 0
           AND (checks_at IS NULL OR checks_at <= ?1)
         ORDER BY checks_at IS NOT NULL, checks_at
         LIMIT ?2`,
      ).bind(before, limit).all();
      return results.filter((row) => Number.isInteger(row.app) && row.app > 0);
    },
    async saveChecks(id, checks, now) {
      await db.prepare("UPDATE game_signals SET checks = ?1, checks_at = ?2 WHERE id = ?3").bind(JSON.stringify(checks), now, id).run();
    },
    async checksFor(id) {
      const { results } = await db.prepare("SELECT checks, devices FROM game_signals WHERE id = ?1").bind(id).all();
      return results[0] ?? null;
    },
  };
}

// ---------------------------------------------------------------- responses

const NO_STORE = { "cache-control": "private, no-store" };
// Checks change about weekly; an hour at the edge spares the database.
const PUBLIC_CACHE = { "cache-control": "public, max-age=3600" };
// A game not checked yet may be checked within the hour.
const SHORT_CACHE = { "cache-control": "public, max-age=300" };

function json(body, status, cache) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json", "x-content-type-options": "nosniff", ...cache },
  });
}
