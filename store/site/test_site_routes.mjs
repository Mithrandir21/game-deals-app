import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { test } from "node:test";
import { handleSiteRequest } from "./site-routes.mjs";

const eventJson = readFileSync(new URL("./winter-sale-2026.json", import.meta.url), "utf8");
const testEventJson = readFileSync(new URL("./winter-sale-2026-test.json", import.meta.url), "utf8");
const request = (path, method = "GET") => new Request(`https://gamedeals.bam.pm${path}`, { method });

test("the event route serves JSON with a server date and no-store", async () => {
  const response = handleSiteRequest(request("/events/winter-sale-2026.json"), "<html></html>", eventJson);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.match(response.headers.get("content-type"), /application\/json/);
  assert.ok(Number.isFinite(Date.parse(response.headers.get("date"))));
  assert.equal(JSON.parse(await response.text()).enabled, false);
});

test("HEAD returns the event headers without a body", async () => {
  const response = handleSiteRequest(request("/events/winter-sale-2026.json", "HEAD"), "<html></html>", eventJson);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.equal(await response.text(), "");
});

test("the support page and legacy redirect keep their behaviour", async () => {
  const home = handleSiteRequest(request("/"), "<html>support</html>", eventJson);
  const unknown = handleSiteRequest(request("/other"), "<html>support</html>", eventJson);
  assert.equal(await home.text(), "<html>support</html>");
  assert.equal(home.headers.get("cache-control"), "public, max-age=300");
  assert.equal(unknown.status, 302);
  assert.equal(unknown.headers.get("location"), "https://gamedeals.bam.pm/");
});

test("unsupported methods cannot change the document", () => {
  const response = handleSiteRequest(request("/events/winter-sale-2026.json", "POST"), "", eventJson);
  assert.equal(response.status, 405);
});

test("the test event route serves the test document with the same headers", async () => {
  const response = handleSiteRequest(request("/events/winter-sale-2026-test.json"), "<html></html>", eventJson, testEventJson);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.ok(Number.isFinite(Date.parse(response.headers.get("date"))));
  assert.equal(JSON.parse(await response.text()).eventId, "steam-winter-2026-test");
});

test("without a test document the test path redirects like any unknown path", () => {
  const response = handleSiteRequest(request("/events/winter-sale-2026-test.json"), "<html></html>", eventJson);
  assert.equal(response.status, 302);
});

test("the sales dates are served as public JSON for the countdown widgets", async () => {
  const salesJson = '{"schemaVersion":1,"sales":[]}';
  const response = handleSiteRequest(request("/events/sales.json"), "<html></html>", eventJson, testEventJson, salesJson);
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("content-type"), "application/json; charset=utf-8");
  assert.equal(response.headers.get("cache-control"), "public, max-age=3600");
  assert.equal(await response.text(), salesJson);
  const head = handleSiteRequest(request("/events/sales.json", "HEAD"), "", eventJson, testEventJson, salesJson);
  assert.equal(await head.text(), "");
});

const saleJson = readFileSync(new URL("./sale.json", import.meta.url), "utf8");
const saleTestJson = readFileSync(new URL("./sale-test.json", import.meta.url), "utf8");
const site = (path, method = "GET") =>
  handleSiteRequest(request(path, method), "<html></html>", eventJson, testEventJson, "{}", saleJson, saleTestJson);

test("the current-sale file is served like the winter one: no-store, with a server date", async () => {
  const response = site("/events/sale.json");
  assert.equal(response.status, 200);
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.match(response.headers.get("content-type"), /application\/json/);
  assert.ok(Number.isFinite(Date.parse(response.headers.get("date"))));
  const document = JSON.parse(await response.text());
  assert.equal(document.schemaVersion, 2);
  assert.equal(document.enabled, false);
  assert.equal(await site("/events/sale.json", "HEAD").text(), "");
});

test("the current-sale test file is served apart from the real one", async () => {
  const response = site("/events/sale-test.json");
  assert.equal(response.headers.get("cache-control"), "no-store");
  assert.match(JSON.parse(await response.text()).eventId, /-test$/);
});

test("older apps still get the winter file next to the current-sale file", async () => {
  assert.equal(JSON.parse(await site("/events/winter-sale-2026.json").text()).eventId, "steam-winter-2026");
});

test("without the current-sale files their paths redirect like any unknown path", () => {
  const response = handleSiteRequest(request("/events/sale.json"), "<html></html>", eventJson, testEventJson, "{}");
  assert.equal(response.status, 302);
  assert.equal(site("/events/sale.json", "POST").status, 405);
});
