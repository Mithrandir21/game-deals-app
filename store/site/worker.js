import html from "./index.html";
import winterSaleEvent from "./winter-sale-2026.json";
import winterSaleTestEvent from "./winter-sale-2026-test.json";
import saleEvent from "./sale.json";
import saleTestEvent from "./sale-test.json";
import sales from "./sales.json";
import { handleSiteRequest } from "./site-routes.mjs";
import { handleShareRequest, isShareRoute } from "./share-routes.mjs";
import { handleWishlistRequest, isWishlistRoute } from "./wishlist-routes.mjs";
import { handleSignalsRequest, isSignalsRoute } from "./signals-routes.mjs";
import { handleFlagsRequest, isFlagsRoute } from "./flags-routes.mjs";
import { handleDeviceChecksRequest, isDeviceChecksRoute, refreshDeviceRatings } from "./device-ratings.mjs";

export default {
  async fetch(request, env, ctx) {
    // Shared game and wishlist links and the app-link files first; everything else is the support page and the
    // event documents.
    const { pathname } = new URL(request.url);
    if (isShareRoute(pathname)) return handleShareRequest(request, env, ctx);
    if (isWishlistRoute(pathname)) return handleWishlistRequest(request, env, ctx);
    if (isSignalsRoute(pathname)) return handleSignalsRequest(request, env, ctx);
    if (isFlagsRoute(pathname)) return handleFlagsRequest(request, env);
    if (isDeviceChecksRoute(pathname)) return handleDeviceChecksRequest(request, env);
    return handleSiteRequest(
      request, html, JSON.stringify(winterSaleEvent), JSON.stringify(winterSaleTestEvent), JSON.stringify(sales),
      JSON.stringify(saleEvent), JSON.stringify(saleTestEvent),
    );
  },

  // The hourly timer (wrangler.toml): Valve's device ratings for cached games, from Steam.
  async scheduled(event, env, ctx) {
    ctx.waitUntil(refreshDeviceRatings(env));
  },
};
