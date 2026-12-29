// The 2026 Winter Sale's own file, read by app versions before the current-sale file. Keep serving it, switched off,
// so those versions hide their guide.
const EVENT_PATH = "/events/winter-sale-2026.json";
// Read only by debug builds with the developer screen's test switch on; never by a release build.
const TEST_EVENT_PATH = "/events/winter-sale-2026-test.json";
// The current-sale file every newer app reads: one sale at a time, its name, dates, wording and look. Change it for each
// sale; the app needs no release. Its test twin works like the winter one.
export const SALE_PATH = "/events/sale.json";
export const SALE_TEST_PATH = "/events/sale-test.json";
// The big-sale dates the countdown widgets read (sales.json). Public, so browsers and the edge may keep it an hour.
export const SALES_PATH = "/events/sales.json";

export function handleSiteRequest(request, html, eventJson, testEventJson, salesJson, saleJson, saleTestJson) {
  if (request.method !== "GET" && request.method !== "HEAD") {
    return new Response("Method not allowed", { status: 405, headers: { allow: "GET, HEAD" } });
  }

  const { pathname } = new URL(request.url);
  const isSaleFile = (pathname === SALE_PATH && saleJson !== undefined) || (pathname === SALE_TEST_PATH && saleTestJson !== undefined);
  if (pathname === EVENT_PATH || (pathname === TEST_EVENT_PATH && testEventJson !== undefined) || isSaleFile) {
    const body = { [EVENT_PATH]: eventJson, [TEST_EVENT_PATH]: testEventJson, [SALE_PATH]: saleJson, [SALE_TEST_PATH]: saleTestJson }[pathname];
    return new Response(request.method === "HEAD" ? null : body, {
      headers: {
        "content-type": "application/json; charset=utf-8",
        "cache-control": "no-store",
        "date": new Date().toUTCString(),
        "x-content-type-options": "nosniff",
      },
    });
  }

  if (pathname === SALES_PATH && salesJson !== undefined) {
    return new Response(request.method === "HEAD" ? null : salesJson, {
      headers: {
        "content-type": "application/json; charset=utf-8",
        "cache-control": "public, max-age=3600",
        "x-content-type-options": "nosniff",
      },
    });
  }

  if (pathname !== "/" && pathname !== "/index.html") {
    return Response.redirect(new URL("/", request.url).toString(), 302);
  }

  return new Response(request.method === "HEAD" ? null : html, {
    headers: {
      "content-type": "text/html; charset=utf-8",
      "cache-control": "public, max-age=300",
      "x-content-type-options": "nosniff",
    },
  });
}
