import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { test } from "node:test";
import {
  CLAIM_TIMEOUT_MS, HISTORY_BYTES_PER_REQUEST, MAX_HISTORY_BYTES, MAX_IDS, MAX_REFRESH_PER_REQUEST, REFRESH_AFTER_MS, WEEKS,
  d1Store, handleSignalsRequest, isSignalsRoute, parseIds, toSignals, weeklyMaxCuts,
} from "./signals-routes.mjs";

const DAY = 24 * 60 * 60 * 1000;
const WEEK = 7 * DAY;
const NOW = Date.parse("2026-11-23T12:00:00Z");
const ID = "018d937f-07c2-7155-b6e2-f5f9b3c5b7a5";
const ID2 = "018d937f-1ae9-734c-ba47-bd357cf07edd";
const many = (count) => Array.from({ length: count }, (_, n) => `018d937f-0000-7000-8000-${String(n).padStart(12, "0")}`);

/** A D1Database stand-in over Node's SQLite, with the real schema from migrations/, so the SQL itself is tested. */
function d1() {
  const sqlite = new DatabaseSync(":memory:");
  for (const migration of ["0001_game_signals.sql", "0002_itad_budget.sql", "0003_device_ratings.sql"]) {
    sqlite.exec(readFileSync(new URL(`./migrations/${migration}`, import.meta.url), "utf8"));
  }
  const statement = (sql, params = []) => ({
    bind: (...values) => statement(sql, values),
    all: async () => ({ results: sqlite.prepare(sql).all(...params) }),
    run: async () => ({ meta: { changes: Number(sqlite.prepare(sql).run(...params).changes) } }),
  });
  return {
    sqlite,
    prepare: (sql) => statement(sql),
    batch: async (statements) => Promise.all(statements.map((s) => s.run())),
    row: (id) => sqlite.prepare("SELECT * FROM game_signals WHERE id = ?").get(id),
  };
}

const info = (id) => ({
  id,
  title: "Hades",
  releaseDate: "2020-09-17",
  appid: 1145360,
  tags: ["Action Roguelike", "Indie", "  Hack and Slash ", "", 7, "x".repeat(61), "A", "B", "C", "D", "E", "F", "G", "H"],
  developers: [{ id: 1, name: "  " }, { id: 2, name: "Supergiant Games" }],
  reviews: [
    { score: 88, source: "Metascore", count: 50 },
    { score: 98, source: "Steam", count: 250000, url: "https://store.steampowered.com/app/1145360" },
  ],
  stats: { rank: 12, waitlisted: 45000, collected: 120000 },
  players: { recent: 4000, day: 9000, week: 15000, peak: 37000 },
});
const change = (daysAgo, shop, cut) =>
  ({ timestamp: new Date(NOW - daysAgo * DAY).toISOString(), shop: { id: shop, name: `Shop ${shop}` }, deal: cut === null ? null : { price: { amount: 1 }, cut } });

function fakeItad({ infoStatus = () => 200, historyStatus = 200, history = [], historyBody = null } = {}) {
  const calls = [];
  const fetch = async (url, init = {}) => {
    calls.push({ url, init });
    const id = new URL(url).searchParams.get("id");
    if (url.includes("/games/info/v2")) {
      const status = infoStatus(id);
      return new Response(JSON.stringify(status === 200 ? info(id) : { status }), { status });
    }
    if (url.includes("/games/history/v2")) {
      // Like ITAD: a `since` with fractions of a second is refused ("Invalid 'since' format").
      const since = new URL(url).searchParams.get("since");
      if (since !== null && !/^\d{4}-\d\d-\d\dT\d\d:\d\d:\d\d(Z|[+-]\d\d:\d\d)$/.test(since)) {
        return new Response(JSON.stringify({ status_code: 400, reason_phrase: "Invalid 'since' format" }), { status: 400 });
      }
      if (historyBody !== null) return new Response(historyBody(id), { status: historyStatus });
      // Like ITAD: only the changes after `since`.
      const after = since === null ? -Infinity : Date.parse(since);
      return new Response(JSON.stringify(history.filter((e) => Date.parse(e.timestamp) > after)), { status: historyStatus });
    }
    throw new Error(`unexpected ${url}`);
  };
  return { fetch, calls };
}

const post = (body, method = "POST") => ({
  method,
  url: "https://gamedeals.bam.pm/api/signals/v1",
  json: async () => (typeof body === "string" ? JSON.parse(body) : body),
});

async function ask(db, ids, { itad = fakeItad(), now = NOW, env = {} } = {}) {
  const response = await handleSignalsRequest(post({ ids }), { ITAD_API_KEY: "test-key", SIGNALS_DB: db, ...env }, undefined, { fetch: itad.fetch, now: () => now });
  return { response, body: await response.json(), itad };
}

// ---------------------------------------------------------------- the weekly discount series

test("each week holds the deepest discount any store had during it, oldest week first", () => {
  const history = [
    change(30, 1, 50), change(23, 1, 0), // Steam: −50% from 30 to 23 days ago
    change(26, 2, 75), change(25, 2, 0), // another store: −75% for one day inside that sale
    change(3, 1, 20), // −20% since 3 days ago, still on
  ];
  const cuts = weeklyMaxCuts(history, NOW);
  assert.equal(cuts.length, WEEKS);
  // Weeks end 0, 7, 14, 21, 28 and 35 days ago: the −50% sale spans the weeks ending 21 and 28 days ago.
  assert.deepEqual(cuts.slice(-6), [0, 50, 75, 0, 0, 20]);
  assert.ok(cuts.slice(0, -6).every((c) => c === 0));
});

test("a sale that started before the window counts from the window's start; one ending on a boundary stays in its week", () => {
  const history = [change(WEEKS * 7 + 20, 1, 40), change(WEEKS * 7 - 7, 1, 0)];
  const cuts = weeklyMaxCuts(history, NOW);
  assert.deepEqual(cuts.slice(0, 2), [40, 0]);
});

test("a deal a live store was running when the weeks began counts; a store that never changed inside them doesn't", () => {
  // Found by CodeRabbit (P16): reading only the changes since the window began missed store 1's deal at its start.
  // Store 2 last said 54% off six years ago and nothing since: ITAD doesn't close out deals at stores it stopped tracking.
  const history = [change(WEEKS * 7 + 60, 1, 30), change(WEEKS * 7 - 20, 1, 0), change(2200, 2, 54)];
  const cuts = weeklyMaxCuts(history, NOW);
  assert.deepEqual(cuts.slice(0, 4), [30, 30, 30, 0]);
  assert.ok(cuts.every((c) => c <= 30), "the stale 54% is not counted");
});

test("after the first full read, a refresh asks only for changes since its weeks began, and gets the same weeks", async () => {
  const db = d1();
  // A store on sale from before the weeks until 50 days after they began, then a sale three weeks before the refresh.
  const history = [change(WEEKS * 7 + 40, 1, 60), change(WEEKS * 7 - 50, 1, 0), change(30, 1, 25), change(20, 1, 0)];
  await ask(db, [ID], { itad: fakeItad({ history }) });
  const first = JSON.parse(db.row(ID).data);
  assert.deepEqual(first.historyBoundary, { at: NOW - WEEKS * WEEK, shops: { 1: 60 } });

  const later = NOW + REFRESH_AFTER_MS + 1000;
  const refreshed = await ask(db, [ID], { itad: fakeItad({ history }), now: later });
  const since = new URL(refreshed.itad.calls.find((c) => c.url.includes("history")).url).searchParams.get("since");
  assert.equal(since, new Date(NOW - WEEKS * WEEK).toISOString().replace(/\.\d+Z$/, "Z"));
  assert.deepEqual(JSON.parse(db.row(ID).data).weeklyMaxCut, weeklyMaxCuts(history, later), "same as reading it all again");
  assert.equal(refreshed.body.games[ID].historyBoundary, undefined, "the stores' state is for the Worker, not the phones");
});

test("a history too big to read leaves the weeks out instead of guessing them", async () => {
  const db = d1();
  await ask(db, [ID], { itad: fakeItad({ historyBody: () => `[${" ".repeat(MAX_HISTORY_BYTES)}]` }) });
  const stored = JSON.parse(db.row(ID).data);
  assert.deepEqual(stored.weeklyMaxCut, []);
  assert.equal(stored.historyBoundary, null, "the next refresh tries the whole read again");
});

test("one request parses at most its share of history; a game over it is read by a later request", async () => {
  const db = d1();
  const big = `[${" ".repeat(Math.ceil(HISTORY_BYTES_PER_REQUEST * 0.6))}]`;
  await ask(db, [ID, ID2], { itad: fakeItad({ historyBody: () => big }) });
  const rows = [db.row(ID), db.row(ID2)];
  assert.equal(rows.filter((r) => r.data !== null).length, 1, "the first history is read");
  assert.equal(rows.filter((r) => r.data === null && r.claimed_at === NOW).length, 1, "the other keeps its claim, to be tried later");
});

test("a store that stops selling ends its discount; odd entries are ignored", () => {
  const history = [change(10, 1, 60), change(8, 1, null), { timestamp: "nope", shop: { id: 3 }, deal: { cut: 90 } }, { shop: { id: 4 } }];
  const cuts = weeklyMaxCuts(history, NOW);
  assert.deepEqual(cuts.slice(-2), [60, 0]);
});

test("signals carry Steam's review, players and ITAD counts, with missing parts as null", () => {
  const signals = toSignals(info(ID), [], NOW);
  assert.equal(signals.updated, NOW);
  assert.deepEqual(signals.review, { score: 98, count: 250000, source: "Steam" });
  assert.deepEqual(signals.players, { recent: 4000, day: 9000, week: 15000, peak: 37000 });
  assert.equal(signals.waitlisted, 45000);
  assert.equal(signals.collected, 120000);
  assert.equal(signals.rank, 12);
  const bare = toSignals({ reviews: [{ source: "Metascore", score: 70 }] }, [], NOW);
  assert.deepEqual(bare.review, { score: 70, count: null, source: "Metascore" });
  assert.equal(bare.players, null);
  assert.equal(bare.waitlisted, null);
  assert.equal(toSignals({}, [], NOW).review, null);
});

test("signals say what the game is: up to ten tags, the first named developer, the release year and the Steam app", () => {
  const signals = toSignals(info(ID), [], NOW);
  assert.deepEqual(signals.tags, ["Action Roguelike", "Indie", "Hack and Slash", "A", "B", "C", "D", "E", "F", "G"]);
  assert.equal(signals.developer, "Supergiant Games");
  assert.equal(signals.releaseYear, 2020);
  assert.equal(signals.steamAppId, 1145360);
  const bare = toSignals({ releaseDate: "TBA", developers: "nope", tags: "nope" }, [], NOW);
  assert.deepEqual(bare.tags, []);
  assert.equal(bare.developer, null);
  assert.equal(bare.releaseYear, null);
  assert.equal(bare.steamAppId, null);
});

// ---------------------------------------------------------------- the request

test("only POST is accepted, and only a list of 1 to 50 ITAD ids", async () => {
  assert.ok(isSignalsRoute("/api/signals/v1"));
  assert.ok(!isSignalsRoute("/api/signals/v1/x"));
  const get = await handleSignalsRequest(post({}, "GET"), { ITAD_API_KEY: "k", SIGNALS_DB: d1() }, undefined, {});
  assert.equal(get.status, 405);
  for (const body of [{}, { ids: [] }, { ids: "x" }, { ids: [ID, 7] }, { ids: ["half-life"] }, { ids: many(MAX_IDS + 1) }]) {
    const response = await handleSignalsRequest(post(body), { ITAD_API_KEY: "k", SIGNALS_DB: d1() }, undefined, {});
    assert.equal(response.status, 400, JSON.stringify(body));
  }
  const broken = await handleSignalsRequest({ method: "POST", json: async () => { throw new SyntaxError("bad"); } }, { ITAD_API_KEY: "k", SIGNALS_DB: d1() }, undefined, {});
  assert.equal(broken.status, 400);
  assert.deepEqual(parseIds({ ids: [ID.toUpperCase(), ID, ID2] }), [ID, ID2]);
});

test("without the database or the ITAD key the endpoint says so instead of failing", async () => {
  for (const env of [{ ITAD_API_KEY: "k" }, { SIGNALS_DB: d1() }]) {
    const response = await handleSignalsRequest(post({ ids: [ID] }), env, undefined, {});
    assert.equal(response.status, 503);
  }
});

test("a first ask answers at once with the games pending, and fetches them in the background", async () => {
  const db = d1();
  const first = await ask(db, [ID, ID2]);
  assert.equal(first.response.status, 200);
  assert.equal(first.response.headers.get("cache-control"), "private, no-store");
  assert.deepEqual(first.body, { games: {}, pending: [ID, ID2] });
  // Two ITAD calls per game: info and, the first time, the whole US history, with the key in a header.
  assert.equal(first.itad.calls.length, 4);
  const historyCall = first.itad.calls.find((c) => c.url.includes("history"));
  assert.match(historyCall.url, /country=US/);
  assert.match(historyCall.url, /since=2000-01-01T00%3A00%3A00Z(&|$)/, "whole seconds only: ITAD refuses milliseconds");
  for (const call of first.itad.calls) {
    assert.equal(call.init.headers["ITAD-API-Key"], "test-key");
    assert.doesNotMatch(call.url, /test-key/);
  }

  const second = await ask(db, [ID, ID2], { now: NOW + 60_000 });
  assert.deepEqual(second.body.pending, []);
  assert.deepEqual(Object.keys(second.body.games).sort(), [ID, ID2]);
  assert.equal(second.body.games[ID].review.score, 98);
  assert.equal(second.itad.calls.length, 0, "fresh rows cost ITAD nothing");
});

test("the database holds public game data keyed by game id, and nothing else", async () => {
  const db = d1();
  await ask(db, [ID]);
  const columns = db.sqlite.prepare("PRAGMA table_info(game_signals)").all().map((c) => c.name);
  // devices/checks hold Valve's public device ratings (device-ratings.mjs).
  assert.deepEqual(columns, ["id", "data", "updated_at", "claimed_at", "devices", "devices_at", "checks", "checks_at"]);
  const row = db.row(ID);
  assert.equal(row.updated_at, NOW);
  assert.equal(row.claimed_at, null);
  assert.deepEqual(Object.keys(JSON.parse(row.data)).sort(), ["collected", "developer", "historyBoundary", "players", "rank", "releaseYear", "review", "steamAppId", "tags", "updated", "waitlisted", "weeklyMaxCut"]);
});

test("rows older than a day are served while they refresh", async () => {
  const db = d1();
  await ask(db, [ID]);
  const later = NOW + REFRESH_AFTER_MS + 1000;
  const stale = await ask(db, [ID], { now: later });
  assert.equal(stale.body.games[ID].updated, NOW, "the old row is served");
  assert.equal(stale.itad.calls.length, 2, "and refreshed");
  assert.equal(db.row(ID).updated_at, later);
});

test("a refresh another request is running isn't started again until it times out", async () => {
  const db = d1();
  db.sqlite.prepare("INSERT INTO game_signals (id, claimed_at) VALUES (?, ?)").run(ID, NOW - 1000);
  const busy = await ask(db, [ID]);
  assert.deepEqual(busy.body.pending, [ID]);
  assert.equal(busy.itad.calls.length, 0);
  const timedOut = await ask(db, [ID], { now: NOW - 1000 + CLAIM_TIMEOUT_MS });
  assert.equal(timedOut.itad.calls.length, 2);
});

test("games other requests are refreshing don't take the refresh slots of the rest", async () => {
  // The same three claimed games were picked every time, so the fourth never was (CodeRabbit on #336).
  const db = d1();
  const ids = many(MAX_REFRESH_PER_REQUEST + 1);
  for (const id of ids.slice(0, MAX_REFRESH_PER_REQUEST)) {
    db.sqlite.prepare("INSERT INTO game_signals (id, claimed_at) VALUES (?, ?)").run(id, NOW - 1000);
  }
  const result = await ask(db, ids);
  assert.deepEqual(result.body.pending, ids);
  assert.equal(result.itad.calls.length, 2);
  assert.ok(result.itad.calls.every((call) => call.url.includes(ids.at(-1))), "the unclaimed game is refreshed");
});

test("a row another request refreshed after this one read it can't be claimed again until it is stale", async () => {
  const db = d1();
  db.sqlite.prepare("INSERT INTO game_signals (id, data, updated_at) VALUES (?, ?, ?)").run(ID, "{}", NOW - 1000);
  const store = d1Store(db);
  assert.deepEqual(await store.claim([ID], NOW), []);
  assert.deepEqual(await store.claim([ID], NOW - 1000 + REFRESH_AFTER_MS), [ID]);
});

test("a refresh that outlived its claim doesn't overwrite a newer one saved since", async () => {
  const db = d1();
  const store = d1Store(db);
  assert.deepEqual(await store.claim([ID], NOW), [ID]);
  const later = NOW + CLAIM_TIMEOUT_MS;
  assert.deepEqual(await store.claim([ID], later), [ID], "the first claim timed out");
  await store.save(ID, { newer: true }, later);
  await store.save(ID, { newer: false }, NOW); // the first refresh finally returns
  assert.deepEqual(JSON.parse(db.row(ID).data), { newer: true });
  assert.equal(db.row(ID).updated_at, later);
});

test("a failed refresh keeps its claim, so ITAD isn't asked again until the claim times out", async () => {
  const db = d1();
  const failing = fakeItad({ historyStatus: 429 });
  await ask(db, [ID], { itad: failing });
  assert.equal(db.row(ID).data, null);
  assert.equal(db.row(ID).claimed_at, NOW);
  const retry = await ask(db, [ID], { now: NOW + 60_000 });
  assert.equal(retry.itad.calls.length, 0);
  assert.deepEqual(retry.body.pending, [ID]);
});

test("a game ITAD doesn't know is left out, not pending, and not asked about again for a day", async () => {
  const db = d1();
  await ask(db, [ID], { itad: fakeItad({ infoStatus: () => 404 }) });
  const next = await ask(db, [ID], { now: NOW + 60_000 });
  assert.deepEqual(next.body, { games: {}, pending: [] });
  assert.equal(next.itad.calls.length, 0);
});

test("one request refreshes at most three games, missing ones before stale ones", async () => {
  const db = d1();
  const ids = many(MAX_IDS);
  const first = await ask(db, ids);
  assert.equal(MAX_REFRESH_PER_REQUEST, 3, "kept small for the Workers Free CPU budget");
  assert.equal(first.body.pending.length, MAX_IDS);
  assert.equal(first.itad.calls.length, MAX_REFRESH_PER_REQUEST * 2);
  const fetched = new Set(first.itad.calls.map((c) => new URL(c.url).searchParams.get("id")));
  assert.deepEqual([...fetched].sort(), ids.slice(0, MAX_REFRESH_PER_REQUEST).sort());

  // A day later the first three are stale and the rest are still missing: the missing ones go first.
  const later = await ask(db, ids, { now: NOW + REFRESH_AFTER_MS + CLAIM_TIMEOUT_MS });
  const next = new Set(later.itad.calls.map((c) => new URL(c.url).searchParams.get("id")));
  assert.deepEqual([...next].sort(), ids.slice(MAX_REFRESH_PER_REQUEST, 2 * MAX_REFRESH_PER_REQUEST).sort());
});

test("a database failure gets a clear error, not a crash", async () => {
  const db = { prepare: () => ({ bind: () => ({ all: async () => { throw new Error("D1 down"); } }) }) };
  const response = await handleSignalsRequest(post({ ids: [ID] }), { ITAD_API_KEY: "k", SIGNALS_DB: db }, undefined, {});
  assert.equal(response.status, 503);
});

// ---------------------------------------------------------------- ITAD trouble (hardening, 2026-11-24)

test("ITAD rate-limiting the info call keeps the claim too, so it isn't hammered", async () => {
  const db = d1();
  await ask(db, [ID], { itad: fakeItad({ infoStatus: () => 429 }) });
  assert.equal(db.row(ID).data, null);
  assert.equal(db.row(ID).claimed_at, NOW);
  const retry = await ask(db, [ID], { now: NOW + 60_000 });
  assert.equal(retry.itad.calls.length, 0);
  assert.deepEqual(retry.body.pending, [ID]);
  const later = await ask(db, [ID], { now: NOW + CLAIM_TIMEOUT_MS });
  assert.equal(later.itad.calls.length, 2, "tried again once the claim times out");
});

test("an ITAD answer of the wrong shape still stores a row, with what can't be read left empty", async () => {
  const db = d1();
  const odd = {
    title: 5, tags: "Indie", developers: { name: "Nobody" }, reviews: "great", stats: [1, 2], players: 7, appid: "1145360",
    releaseDate: 2020,
  };
  const fetch = async (url) => new Response(JSON.stringify(url.includes("/games/info/v2") ? odd : { not: "a list" }), { status: 200 });
  await ask(db, [ID], { itad: { fetch, calls: [] } });

  const stored = JSON.parse(db.row(ID).data);
  assert.deepEqual(stored.tags, []);
  assert.equal(stored.developer, null);
  assert.equal(stored.review, null);
  assert.equal(stored.players, null);
  assert.equal(stored.waitlisted, null);
  assert.equal(stored.steamAppId, null);
  assert.equal(stored.releaseYear, null);
  assert.deepEqual(stored.weeklyMaxCut, [], "an unreadable history is no weeks, not two years without a sale");
  const next = await ask(db, [ID], { now: NOW + 60_000 });
  assert.deepEqual(Object.keys(next.body.games), [ID], "the row is served");
});

test("a body that isn't an object, or ids padded with junk, is refused before touching the database", async () => {
  let touched = false;
  const db = { prepare: () => { touched = true; throw new Error("should not be reached"); } };
  for (const body of [null, [ID], { ids: [ID, null] }, { ids: [` ${ID}`] }, { ids: [`${ID}x`] }]) {
    const response = await handleSignalsRequest(post(body), { ITAD_API_KEY: "k", SIGNALS_DB: db }, undefined, {});
    assert.equal(response.status, 400, JSON.stringify(body));
  }
  assert.equal(touched, false);
});
