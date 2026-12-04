import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { test } from "node:test";
import { ITAD_CALLS_PER_WINDOW, WINDOW_MS, admitted, d1Budget } from "./upstream-limits.mjs";
import { handleShareRequest } from "./share-routes.mjs";
import { handleWishlistRequest, wishlistPath } from "./wishlist-routes.mjs";
import { handleSignalsRequest } from "./signals-routes.mjs";

const NOW = Date.parse("2026-12-01T12:00:00Z");
const DAY = 24 * 60 * 60 * 1000;
const ID = "018d937f-07c2-7155-b6e2-f5f9b3c5b7a5";
const ID2 = "018d937f-1ae9-734c-ba47-bd357cf07edd";

/** A D1Database stand-in over Node's SQLite with the real migrations (as in test_signals_routes.mjs). */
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
    rows: () => sqlite.prepare("SELECT id, data FROM game_signals ORDER BY id").all(),
  };
}

/** A budget that refuses everything, counting what was asked for. */
const empty = () => ({ asked: 0, async take(pool, calls) { this.asked += calls; return false; } });

function countingItad() {
  const calls = [];
  const fetch = async (url) => {
    calls.push(url);
    if (url.includes("/games/info/v2")) return new Response(JSON.stringify({ title: "Hades", assets: {} }), { status: 200 });
    return new Response("[]", { status: 200 });
  };
  return { fetch, calls };
}

const get = (path, ip) => ({
  method: "GET",
  url: `https://gamedeals.bam.pm${path}`,
  headers: new Headers(ip ? { "cf-connecting-ip": ip } : {}),
});

// ---------------------------------------------------------------- the shared cap

test("the cap grants calls until the window's share is used, refuses without reserving, and resets each window", async () => {
  const db = d1();
  let windows = 0;
  const budget = d1Budget(db, async () => { windows += 1; });
  const cap = ITAD_CALLS_PER_WINDOW.signals;
  let granted = 0;
  while (await budget.take("signals", 2, NOW)) granted += 2;
  assert.equal(granted, cap - (cap % 2));
  assert.equal(await budget.take("signals", 2, NOW), false);
  assert.equal(await budget.take("pages", 2, NOW), true, "the pools are separate");
  const used = () => db.sqlite.prepare("SELECT used FROM itad_budget WHERE pool = 'signals'").get().used;
  assert.equal(used(), granted, "a refusal reserves nothing");
  assert.equal(windows, 2, "one new window per pool");

  assert.equal(await budget.take("signals", 2, NOW + WINDOW_MS), true, "the next window starts afresh");
  assert.equal(used(), 2);
  assert.equal(windows, 3);
});

test("the per-IP limit keys on route and IP, and lets requests through without the binding or when it fails", async () => {
  const keys = [];
  const limiter = (success) => ({ limit: async ({ key }) => { keys.push(key); return { success }; } });
  assert.equal(await admitted({ REQUEST_LIMITER: limiter(false) }, get("/", "203.0.113.9"), "signals"), false);
  assert.deepEqual(keys, ["signals:203.0.113.9"]);
  assert.equal(await admitted({ REQUEST_LIMITER: limiter(true) }, get("/", "203.0.113.9"), "pages"), true);
  assert.equal(await admitted({}, get("/", "203.0.113.9"), "pages"), true);
  assert.equal(await admitted({ REQUEST_LIMITER: limiter(false) }, get("/"), "pages"), true, "no IP: nothing to key on");
  const broken = { limit: async () => { throw new Error("limiter down"); } };
  assert.equal(await admitted({ REQUEST_LIMITER: broken }, get("/", "203.0.113.9"), "pages"), true, "the cap still holds");
});

// ---------------------------------------------------------------- the routes

test("signals over the cap call ITAD for nothing and make no rows for the ids", async () => {
  const db = d1();
  const itad = countingItad();
  const budget = empty();
  const response = await handleSignalsRequest(
    { method: "POST", json: async () => ({ ids: [ID, ID2] }) },
    { ITAD_API_KEY: "k", SIGNALS_DB: db }, undefined, { fetch: itad.fetch, now: () => NOW, budget },
  );
  assert.deepEqual(await response.json(), { games: {}, pending: [ID, ID2] });
  assert.equal(itad.calls.length, 0);
  assert.deepEqual(db.rows(), [], "made-up ids can't grow the database past the cap");
  assert.ok(budget.asked > 0);
});

test("a caller over the per-IP limit is turned away before the database is touched", async () => {
  let touched = false;
  const db = { prepare: () => { touched = true; throw new Error("should not be reached"); } };
  const request = { method: "POST", headers: new Headers({ "cf-connecting-ip": "203.0.113.9" }), json: async () => ({ ids: [ID] }) };
  const response = await handleSignalsRequest(request, { ITAD_API_KEY: "k", SIGNALS_DB: db, REQUEST_LIMITER: { limit: async () => ({ success: false }) } });
  assert.equal(response.status, 429);
  assert.equal(response.headers.get("retry-after"), "60");
  assert.equal(touched, false);
});

test("starting a budget window clears rows that only made-up ids left, and keeps real games", async () => {
  const db = d1();
  const insert = db.sqlite.prepare("INSERT INTO game_signals (id, data, updated_at, claimed_at) VALUES (?, ?, ?, ?)");
  insert.run("unknown-old", '{"unknown":true}', NOW - 3 * DAY, null);
  insert.run("unknown-new", '{"unknown":true}', NOW - DAY, null);
  insert.run("claim-abandoned", null, null, NOW - 2 * DAY);
  insert.run("claim-running", null, null, NOW - 60_000);
  insert.run("real-old", '{"weeklyMaxCut":[]}', NOW - 30 * DAY, null);
  await handleSignalsRequest(
    { method: "POST", json: async () => ({ ids: [ID] }) },
    { ITAD_API_KEY: "k", SIGNALS_DB: db }, undefined, { fetch: countingItad().fetch, now: () => NOW },
  );
  const ids = db.rows().map((r) => r.id);
  assert.deepEqual(ids.filter((id) => id !== ID), ["claim-running", "real-old", "unknown-new"]);
});

test("a game page the cache can't answer, over the cap, shows the unavailable page without calling ITAD", async () => {
  const itad = countingItad();
  const response = await handleShareRequest(get(`/g/${ID}`), { ITAD_API_KEY: "k" }, undefined, { fetch: itad.fetch, cache: null, budget: empty() });
  assert.equal(response.status, 503);
  assert.equal(response.headers.get("cache-control"), "no-store", "never kept");
  assert.equal(itad.calls.length, 0);
});

test("a game page already in the cache is served whatever the limits say", async () => {
  const cached = new Response("<html>cached</html>", { status: 200, headers: { "content-type": "text/html" } });
  const cache = { match: async () => cached.clone(), put: async () => {} };
  const env = { ITAD_API_KEY: "k", REQUEST_LIMITER: { limit: async () => ({ success: false }) } };
  const response = await handleShareRequest(get(`/g/${ID}`, "203.0.113.9"), env, undefined, { cache, budget: empty() });
  assert.equal(response.status, 200);
});

test("a wishlist over the cap shows the unavailable page without calling ITAD", async () => {
  const itad = countingItad();
  const response = await handleWishlistRequest(get(wishlistPath([ID, ID2])), { ITAD_API_KEY: "k" }, undefined,
    { fetch: itad.fetch, cache: null, budget: empty() });
  assert.equal(response.status, 503);
  assert.equal(itad.calls.length, 0);
});

test("a wishlist pays for each ITAD call it makes, from the pages share", async () => {
  const itad = countingItad();
  const taken = [];
  const budget = { async take(pool, calls) { taken.push([pool, calls]); return true; } };
  const response = await handleWishlistRequest(get(wishlistPath([ID, ID2])), { ITAD_API_KEY: "k" }, undefined,
    { fetch: itad.fetch, cache: null, budget });
  assert.equal(response.status, 200);
  assert.equal(taken.length, itad.calls.length, "one reservation per call");
  assert.ok(taken.every(([pool, calls]) => pool === "pages" && calls === 1));
});
