// Limits on what anonymous requests can make the Worker do (CodeRabbit P12/P14).
//
// Anyone can ask for any game id, and a new one costs ITAD calls with the shared key and, for signals, a database row.
// ITAD allows the key 1,000 calls per five minutes, and the app's own requests use it too, so the Worker keeps to a
// share of it:
// - a cap per five-minute window, held in the signals database so every Cloudflare location sees the same count, taken
//   before each ITAD call (and before a new signals row is made). Over it, signals wait and pages show without data.
// - a per-IP limit through Workers' rate limiter (binding REQUEST_LIMITER), checked before any database or ITAD work.
//   It counts per Cloudflare location, so it stops one busy client rather than a spread-out one; the cap covers that.

export const WINDOW_MS = 5 * 60 * 1000;
// Of ITAD's 1,000 calls per five minutes. Signals refresh at most 3 games (6 calls) per request; a page costs 1 to 11.
// `steam` is a separate allowance for Steam's store endpoints (device-ratings.mjs): the hourly timer uses at most 22.
export const ITAD_CALLS_PER_WINDOW = { signals: 200, pages: 150, steam: 30 };

/**
 * The shared cap, in the signals database. take() reserves [calls] from [pool]'s window and says whether it could; a
 * reservation that fails reserves nothing. [onNewWindow] runs once when a request starts a window, for cleanup.
 */
export function d1Budget(db, onNewWindow = null) {
  return {
    async take(pool, calls, now) {
      const cap = ITAD_CALLS_PER_WINDOW[pool];
      if (!cap || calls > cap) return false;
      const windowStart = now - (now % WINDOW_MS);
      const { results } = await db.prepare(
        `INSERT INTO itad_budget (pool, window_start, used) VALUES (?1, ?2, ?3)
         ON CONFLICT(pool) DO UPDATE SET
           used = CASE WHEN itad_budget.window_start = excluded.window_start THEN itad_budget.used + excluded.used ELSE excluded.used END,
           window_start = excluded.window_start
         WHERE itad_budget.window_start <> excluded.window_start OR itad_budget.used + excluded.used <= ?4
         RETURNING used`,
      ).bind(pool, windowStart, calls, cap).all();
      const used = results?.[0]?.used;
      if (typeof used !== "number") return false;
      if (used === calls && onNewWindow) await onNewWindow();
      return true;
    },
  };
}

/** The cap for [env], or null when there is no database to keep it in (then nothing is capped). */
export function budgetFor(env, deps = {}, onNewWindow = null) {
  if (deps.budget !== undefined) return deps.budget;
  return env.SIGNALS_DB ? d1Budget(env.SIGNALS_DB, onNewWindow) : null;
}

/** Takes [calls] from [pool]; true when there is no cap. A database error counts as a refusal. */
export async function spend(budget, pool, calls, now) {
  if (!budget) return true;
  try {
    return await budget.take(pool, calls, now);
  } catch {
    return false;
  }
}

/**
 * Whether this caller may make another [route] request now: 60 a minute per IP and route, at each Cloudflare location.
 * Always true without the binding (tests, local runs) or an IP. The rate limiter failing lets the request through: the
 * shared cap still holds.
 */
export async function admitted(env, request, route) {
  const limiter = env.REQUEST_LIMITER;
  const ip = request.headers?.get?.("cf-connecting-ip");
  if (!limiter || !ip) return true;
  try {
    const { success } = await limiter.limit({ key: `${route}:${ip}` });
    return success !== false;
  } catch {
    return true;
  }
}

/** The answer to a caller over the per-IP limit. */
export function tooManyRequests() {
  return new Response("Too many requests; try again in a minute.", {
    status: 429,
    headers: { "retry-after": "60", "content-type": "text/plain; charset=utf-8", "cache-control": "private, no-store" },
  });
}
