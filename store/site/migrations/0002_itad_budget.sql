-- The Worker's share of the ITAD key's allowance (CodeRabbit P12/P14): one row per pool, counting the ITAD calls made in
-- the current five-minute window. Nothing about users is stored. Apply with:
--   npx wrangler@4 d1 migrations apply gamedeals-signals --remote
CREATE TABLE IF NOT EXISTS itad_budget (
  pool TEXT PRIMARY KEY,        -- "signals" or "pages"
  window_start INTEGER NOT NULL, -- epoch ms the current window began (a multiple of five minutes)
  used INTEGER NOT NULL         -- ITAD calls made in that window
);
