-- Valve's device ratings beside each game's signals (device-ratings.mjs), filled by the Worker's timer from Steam.
-- Public game data only; nothing about users is stored. Apply with:
--   npx wrangler@4 d1 migrations apply gamedeals-signals --remote
ALTER TABLE game_signals ADD COLUMN devices TEXT;     -- the ratings JSON; NULL until the timer rates the game
ALTER TABLE game_signals ADD COLUMN devices_at INTEGER; -- epoch ms the ratings were fetched
ALTER TABLE game_signals ADD COLUMN checks TEXT;      -- Valve's Deck checks JSON; NULL until fetched
ALTER TABLE game_signals ADD COLUMN checks_at INTEGER;  -- epoch ms the checks were fetched
