import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { DatabaseSync } from "node:sqlite";
import { test } from "node:test";
import {
  BATCH_SIZE, CHECKS_PER_RUN, DEVICE_REFRESH_MS, checksFrom, handleDeviceChecksRequest, isDeviceChecksRoute, ratingsFor,
  refreshDeviceRatings, servedRatings, switchOn,
} from "./device-ratings.mjs";
import { handleSignalsRequest } from "./signals-routes.mjs";

const NOW = Date.parse("2026-12-03T12:00:00Z");
const HADES = "018d937f-07c2-7155-b6e2-f5f9b3c5b7a5";
const CYBERPUNK = "018d937f-1ae9-734c-ba47-bd357cf07edd";
const DLC = "018d937f-2222-7000-8000-000000000002";
const NO_STEAM = "018d937f-3333-7000-8000-000000000003";

/** A D1Database stand-in over Node's SQLite with the real migrations, so the SQL itself is tested. */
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
    add: (id, data, extra = {}) => sqlite.prepare(
      "INSERT INTO game_signals (id, data, updated_at, devices, devices_at, checks, checks_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
    ).run(id, JSON.stringify(data), NOW, extra.devices ?? null, extra.devicesAt ?? null, extra.checks ?? null, extra.checksAt ?? null),
  };
}

const flags = (value) => ({ get: async (key) => (key === "flags" ? JSON.stringify({ schemaVersion: 1, flags: { device_ratings: value } }) : null) });
const ON = flags(true);

const item = (appid, platforms, extra = {}) => ({ item_type: 0, id: appid, success: 1, appid, type: 0, platforms, ...extra });
const STEAM = new Map([
  [1145360, item(1145360, { windows: true, mac: true, steam_deck_compat_category: 3, steam_os_compat_category: 2, steam_frame_compat_category: 3, steam_machine_compat_category: 3 })],
  [1091500, item(1091500, { windows: true, steam_deck_compat_category: 3, steam_os_compat_category: 2, steam_frame_compat_category: 2, steam_machine_compat_category: 3, steamos_linux: true })],
  [2138330, item(2138330, { windows: true, steam_deck_compat_category: 0, steam_os_compat_category: 0, steam_frame_compat_category: 0, steam_machine_compat_category: 0 }, { type: 4, related_items: { parent_appid: 1091500 } })],
]);
const REPORT = {
  success: 1,
  results: {
    appid: 1145360,
    resolved_category: 3,
    resolved_items: [
      { display_type: 4, loc_token: "#SteamDeckVerified_TestResult_DefaultConfigurationIsPerformant" },
      { display_type: 2, loc_token: "#SteamDeckVerified_TestResult_UnsupportedAntiCheatConfiguration" },
      { display_type: 1, loc_token: "#SteamOS_TestResult_NotADeckCheck" },
      { display_type: 3, loc_token: "<script>" },
    ],
  },
};

/** Steam stand-in: answers the batch from [known] and the report with REPORT; records every call. */
function fakeSteam({ known = STEAM, itemsStatus = 200, reportStatus = 200 } = {}) {
  const calls = [];
  const fetch = async (url) => {
    calls.push(url);
    if (url.startsWith("https://api.steampowered.com/IStoreBrowseService/GetItems/v1/")) {
      if (itemsStatus !== 200) return new Response("busy", { status: itemsStatus });
      const input = JSON.parse(new URL(url).searchParams.get("input_json"));
      const items = input.ids.map(({ appid }) => known.get(appid) ?? { item_type: 0, id: appid, success: 15, appid });
      return Response.json({ response: { store_items: items } });
    }
    if (url.startsWith("https://store.steampowered.com/saleaction/ajaxgetdeckappcompatibilityreport")) {
      if (reportStatus !== 200) return new Response("busy", { status: reportStatus });
      return Response.json(REPORT);
    }
    throw new Error(`unexpected ${url}`);
  };
  return { calls, fetch, batches: () => calls.filter((u) => u.includes("GetItems")).map((u) => JSON.parse(new URL(u).searchParams.get("input_json")).ids.map((i) => i.appid)) };
}

const run = (db, steam, extra = {}) => refreshDeviceRatings({ SIGNALS_DB: db, FLAGS: ON, ...extra }, { fetch: steam.fetch, now: () => NOW, budget: null });
const devices = (db, id) => JSON.parse(db.row(id).devices);

test("nothing is fetched while the switch is off, missing or unreadable", async () => {
  const db = d1();
  db.add(HADES, { steamAppId: 1145360 });
  const steam = fakeSteam();
  for (const env of [{ FLAGS: flags(false) }, { FLAGS: flags({ enabled: false }) }, { FLAGS: { get: async () => null } }, { FLAGS: { get: async () => "{bad" } }, {}]) {
    assert.deepEqual(await refreshDeviceRatings({ SIGNALS_DB: db, ...env }, { fetch: steam.fetch, now: () => NOW, budget: null }), { skipped: "switched off" });
  }
  assert.equal(steam.calls.length, 0);
  assert.equal(await switchOn({ FLAGS: flags({ enabled: true, payload: {} }) }), true);
});

test("games are rated in one batch with Valve's codes and the native Linux build", async () => {
  const db = d1();
  db.add(HADES, { steamAppId: 1145360 });
  db.add(CYBERPUNK, { steamAppId: 1091500 });
  db.add(NO_STEAM, { steamAppId: null });
  db.add("018d937f-4444-7000-8000-000000000004", { unknown: true });
  const steam = fakeSteam();

  assert.deepEqual(await run(db, steam), { rated: 2, checked: 2 });

  assert.deepEqual(steam.batches(), [[1145360, 1091500]]);
  assert.deepEqual(devices(db, HADES), { app: 1145360, deck: 3, steamOs: 2, machine: 3, frame: 3, linux: false, mac: true, baseGame: null });
  assert.deepEqual(devices(db, CYBERPUNK), { app: 1091500, deck: 3, steamOs: 2, machine: 3, frame: 2, linux: true, mac: false, baseGame: null });
  assert.equal(db.row(HADES).devices_at, NOW);
  assert.equal(db.row(NO_STEAM).devices, null, "a game without a Steam app is never rated");
});

test("DLC takes its base game's ratings, fetched in a second batch", async () => {
  const db = d1();
  db.add(DLC, { steamAppId: 2138330 });
  const steam = fakeSteam();

  await run(db, steam);

  assert.deepEqual(steam.batches(), [[2138330], [1091500]]);
  assert.deepEqual(devices(db, DLC), { app: 2138330, deck: 3, steamOs: 2, machine: 3, frame: 2, linux: true, mac: false, baseGame: 1091500 });
});

test("an app Steam doesn't list is stored as not tested, so it isn't asked about again for a week", async () => {
  const db = d1();
  db.add(HADES, { steamAppId: 999 });
  await run(db, fakeSteam());
  assert.deepEqual(devices(db, HADES), { app: 999, deck: 0, steamOs: 0, machine: 0, frame: 0, linux: false, mac: false, baseGame: null });
});

test("a failed Steam call keeps the old ratings and their date", async () => {
  const db = d1();
  const old = JSON.stringify({ app: 1145360, deck: 2, steamOs: 2, machine: 2, frame: 0, linux: false, baseGame: null });
  db.add(HADES, { steamAppId: 1145360 }, { devices: old, devicesAt: NOW - DEVICE_REFRESH_MS - 1 });

  assert.deepEqual(await run(db, fakeSteam({ itemsStatus: 503, reportStatus: 503 })), { rated: 0, checked: 0 });

  assert.equal(db.row(HADES).devices, old);
  assert.equal(db.row(HADES).devices_at, NOW - DEVICE_REFRESH_MS - 1);
  assert.equal(db.row(HADES).checks, null);
});

test("fresh ratings wait a week, but a changed Steam app is rated again at once", async () => {
  const db = d1();
  const fresh = JSON.stringify({ app: 1145360, deck: 3, steamOs: 2, machine: 3, frame: 3, linux: false, mac: true, baseGame: null });
  db.add(HADES, { steamAppId: 1145360 }, { devices: fresh, devicesAt: NOW - 1000 });
  db.add(CYBERPUNK, { steamAppId: 1091500 }, { devices: fresh, devicesAt: NOW - 1000 });
  const steam = fakeSteam();

  await run(db, steam);

  assert.deepEqual(steam.batches(), [[1091500]]);
  assert.equal(devices(db, CYBERPUNK).app, 1091500);
});

test("ratings saved before they carried the Mac version are fetched again without waiting a week, after never-rated games", async () => {
  const db = d1();
  const before = JSON.stringify({ app: 1145360, deck: 3, steamOs: 2, machine: 3, frame: 3, linux: false, baseGame: null });
  db.add(HADES, { steamAppId: 1145360 }, { devices: before, devicesAt: NOW - 1000 });
  db.add(CYBERPUNK, { steamAppId: 1091500 });
  const steam = fakeSteam();

  await run(db, steam);
  assert.deepEqual(steam.batches(), [[1091500, 1145360]]);
  assert.equal(devices(db, HADES).mac, true);

  await run(db, steam);
  assert.equal(steam.batches().length, 1, "once is enough, for games with and without a Mac version");
});

test("a DLC without a Mac version of its own doesn't take its base game's", () => {
  const items = new Map([
    [1, { success: 1, type: 4, related_items: { parent_appid: 2 }, platforms: { windows: true } }],
    [2, { success: 1, type: 0, platforms: { windows: true, mac: true, steamos_linux: true } }],
  ]);
  assert.equal(ratingsFor(1, items).mac, false);
  assert.equal(ratingsFor(2, items).mac, true);
});

test("never-rated games go first and a run rates at most one batch", async () => {
  const db = d1();
  for (let n = 0; n < BATCH_SIZE + 5; n++) {
    db.add(`018d937f-0000-7000-8000-${String(n).padStart(12, "0")}`, { steamAppId: 10_000 + n }, n < 5
      ? { devices: JSON.stringify({ app: 10_000 + n }), devicesAt: NOW - DEVICE_REFRESH_MS - 1 }
      : {});
  }
  const steam = fakeSteam();
  await run(db, steam);
  const [batch] = steam.batches();
  assert.equal(batch.length, BATCH_SIZE);
  assert.ok(batch.every((app) => app >= 10_005), "the old-but-rated games wait for the next run");
});

test("Deck checks are fetched for Deck-rated games, with Steam's prefix removed and unknown shapes left out", async () => {
  const db = d1();
  db.add(HADES, { steamAppId: 1145360 });
  db.add(DLC, { steamAppId: 2138330 });
  const untested = JSON.stringify({ app: 999, deck: 0, steamOs: 0, machine: 0, frame: 0, linux: false, mac: false, baseGame: null });
  db.add(NO_STEAM, { steamAppId: 999 }, { devices: untested, devicesAt: NOW });
  const steam = fakeSteam();

  await run(db, steam);

  const reports = steam.calls.filter((u) => u.includes("ajaxgetdeckappcompatibilityreport")).map((u) => new URL(u).searchParams.get("nAppID"));
  assert.deepEqual(reports.sort(), ["1091500", "1145360"], "DLC is checked through its base game; untested games aren't checked");
  assert.deepEqual(JSON.parse(db.row(HADES).checks), {
    items: [{ token: "DefaultConfigurationIsPerformant", type: 4 }, { token: "UnsupportedAntiCheatConfiguration", type: 2 }],
  });
  assert.equal(db.row(NO_STEAM).checks, null);
});

test("a run fetches at most CHECKS_PER_RUN reports and stops when the Steam allowance runs out", async () => {
  const db = d1();
  for (let n = 0; n < CHECKS_PER_RUN + 3; n++) {
    db.add(`018d937f-0000-7000-8000-${String(n).padStart(12, "0")}`, { steamAppId: 1145360 },
      { devices: JSON.stringify({ app: 1145360, deck: 3, mac: true }), devicesAt: NOW });
  }
  const steam = fakeSteam();
  await run(db, steam);
  assert.equal(steam.calls.length, CHECKS_PER_RUN);

  let left = 2;
  const budget = { take: async () => left-- > 0 };
  const capped = fakeSteam();
  db.sqlite.exec("UPDATE game_signals SET checks = NULL, checks_at = NULL");
  await refreshDeviceRatings({ SIGNALS_DB: db, FLAGS: ON }, { fetch: capped.fetch, now: () => NOW, budget });
  assert.equal(capped.calls.length, 2);
});

test("checksFrom keeps only well-formed Deck checks, at most twelve", () => {
  assert.deepEqual(checksFrom(null), []);
  const many = Array.from({ length: 20 }, (_, n) => ({ display_type: 4, loc_token: `#SteamDeckVerified_TestResult_Check${n}` }));
  assert.equal(checksFrom(many).length, 12);
  assert.deepEqual(checksFrom([{ display_type: "4", loc_token: "#SteamDeckVerified_TestResult_X" }, { display_type: 4 }]), []);
});

test("ratingsFor treats anything Steam didn't rate as not tested", () => {
  const items = new Map([[5, { success: 1, platforms: { steam_deck_compat_category: 7, steam_os_compat_category: "2" } }]]);
  assert.deepEqual(ratingsFor(5, items), { app: 5, deck: 0, steamOs: 0, machine: 0, frame: 0, linux: false, mac: false, baseGame: null });
});

test("phones get the ratings inside their signals, only for the row's current Steam app", async () => {
  const db = d1();
  const rated = JSON.stringify({ app: 1145360, deck: 3, steamOs: 2, machine: 3, frame: 3, linux: false, mac: true, baseGame: null });
  const dlc = JSON.stringify({ app: 2138330, deck: 3, steamOs: 2, machine: 3, frame: 2, linux: true, baseGame: 1091500 });
  db.add(HADES, { updated: NOW, steamAppId: 1145360 }, { devices: rated, devicesAt: NOW });
  db.add(CYBERPUNK, { updated: NOW, steamAppId: 1091501 }, { devices: rated, devicesAt: NOW });
  db.add(DLC, { updated: NOW, steamAppId: 2138330 }, { devices: dlc, devicesAt: NOW });
  const request = new Request("https://gamedeals.bam.pm/api/signals/v1", { method: "POST", body: JSON.stringify({ ids: [HADES, CYBERPUNK, DLC] }) });

  const body = await (await handleSignalsRequest(request, { SIGNALS_DB: db, ITAD_API_KEY: "k" }, null, { now: () => NOW, budget: null })).json();

  assert.deepEqual(body.games[HADES].devices, { deck: 3, steamOs: 2, machine: 3, frame: 3, linux: false, mac: true, baseGame: false });
  assert.equal(body.games[CYBERPUNK].devices, undefined, "ratings for another Steam app aren't served");
  assert.deepEqual(body.games[DLC].devices, { deck: 3, steamOs: 2, machine: 3, frame: 2, linux: true, baseGame: true });
  assert.equal(servedRatings("{not json", { steamAppId: 1 }), null);
});

test("the checks route reads the database and never calls Steam", async () => {
  const db = d1();
  db.add(HADES, { steamAppId: 1145360 }, {
    devices: JSON.stringify({ app: 1145360, deck: 3, baseGame: null }), devicesAt: NOW,
    checks: JSON.stringify({ items: [{ token: "DefaultConfigurationIsPerformant", type: 4 }] }), checksAt: NOW,
  });
  db.add(CYBERPUNK, { steamAppId: 1091500 });
  const get = (query, method = "GET") => handleDeviceChecksRequest(new Request(`https://gamedeals.bam.pm/api/device-checks/v1${query}`, { method }), { SIGNALS_DB: db });

  const ok = await get(`?id=${HADES.toUpperCase()}`);
  assert.equal(ok.status, 200);
  assert.equal(ok.headers.get("cache-control"), "public, max-age=3600");
  assert.deepEqual(await ok.json(), { items: [{ token: "DefaultConfigurationIsPerformant", type: 4 }], baseGame: false });
  assert.equal((await get(`?id=${CYBERPUNK}`)).status, 404);
  assert.equal((await get(`?id=${NO_STEAM}`)).status, 404);
  assert.equal((await get("?id=nope")).status, 400);
  assert.equal((await get(`?id=${HADES}`, "POST")).status, 405);
  assert.ok(isDeviceChecksRoute("/api/device-checks/v1"));
  assert.ok(!isDeviceChecksRoute("/api/device-checks/v1/"));
});
