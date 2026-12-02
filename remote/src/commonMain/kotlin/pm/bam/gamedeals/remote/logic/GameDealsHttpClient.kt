package pm.bam.gamedeals.remote.logic

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.logging.LogLevel
import io.ktor.client.plugins.logging.Logging
import io.ktor.client.request.url
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.io.IOException
import kotlinx.serialization.json.Json

/**
 * Shared HttpClient factory for the CheapShark and GamerPower remote modules.
 * Wires JSON content negotiation, request/connect timeouts, debug-only Ktor
 * logging, and the per-source base URL.
 *
 * [maxConcurrency] (when non-null) installs a [Semaphore]-backed concurrency cap;
 * [retryOnTooManyRequests] installs a 429 and dropped-connection exponential-backoff retry (so only for requests that
 * are safe to repeat), and [retryOnTransientFailures] widens that retry to timeouts and 5xx. All opt-in so the bare factory is
 * unaffected, while community feeds like GamerPower can match the resilience the ITAD/IGDB clients
 * configure inline.
 *
 * If [engine] is null, the platform-default engine ([httpClient]) is used.
 * Tests can pass a `MockEngine` to drive the same client config against
 * recorded request handlers.
 */
fun gameDealsHttpClient(
    json: Json,
    buildUtil: RemoteBuildUtil,
    baseUrl: String,
    engine: HttpClientEngine? = null,
    maxConcurrency: Int? = null,
    retryOnTooManyRequests: Boolean = false,
    retryOnTransientFailures: Boolean = false,
    maxRetries: Int = DEFAULT_MAX_RETRIES,
): HttpClient {
    val config: HttpClientConfig<*>.() -> Unit = {
        expectSuccess = true

        install(ContentNegotiation) {
            json(json)
        }

        // Opt-in concurrency cap: bounds simultaneous in-flight calls so a fan-out burst can't spike the
        // upstream. A throughput cap, not a per-interval rate limit. Mirrors the ITAD/IGDB limiters.
        if (maxConcurrency != null) {
            install(GameDealsConcurrencyLimiter) { permits = maxConcurrency }
        }

        // Opt-in 429 retry: a throttled request was not processed, so retrying any method is safe. It also retries a
        // dropped connection, which can repeat a request the server already handled: fine for the GETs that use it today
        // (GamerPower), not for a mutation. Honors the server's Retry-After header, otherwise backs off exponentially.
        //
        // [retryOnTransientFailures] additionally weathers timeouts, dropped connections and 5xx. Only
        // enable it for idempotent endpoints — a token grant, not a mutation. Without it a single flaky
        // round-trip takes down everything downstream of that call (Sentry KOTLIN-7: one timed-out
        // Twitch token fetch failed every IGDB-backed section for the rest of the session).
        if (retryOnTooManyRequests || retryOnTransientFailures) {
            install(HttpRequestRetry) {
                this.maxRetries = maxRetries
                retryIf { _, response ->
                    response.status == HttpStatusCode.TooManyRequests ||
                        (retryOnTransientFailures && response.status.value >= 500)
                }
                // A timed-out attempt reaches this check as a cancellation with the timeout as its cause. Without
                // transient retries only dropped connections are retried, as before.
                retryOnExceptionIf { _, cause ->
                    cause is IOException || (retryOnTransientFailures && cause.isRequestTimeout())
                }
                exponentialDelay(respectRetryAfterHeader = true)
            }
        }

        // After HttpRequestRetry on purpose: Ktor runs the first-installed send step outermost, so this order gives
        // each attempt its own timeout. Installed first, the first timeout cancels the whole call and nothing is retried.
        install(HttpTimeout) {
            connectTimeoutMillis = 10_000
            requestTimeoutMillis = 30_000
        }

        when (buildUtil.buildType()) {
            RemoteBuildType.DEBUG -> install(Logging) {
                logger = ktorPlatformLogger
                level = LogLevel.HEADERS
                hideCredentials()
            }
            RemoteBuildType.RELEASE -> Unit
        }

        defaultRequest { url(baseUrl) }
    }

    return if (engine != null) HttpClient(engine, config) else httpClient(config)
}

private fun Throwable.isRequestTimeout(): Boolean = generateSequence(this) { it.cause }.any { it is HttpRequestTimeoutException }

/** Default retry attempts after the initial request when an upstream returns 429. */
const val DEFAULT_MAX_RETRIES = 3

/** Config for [GameDealsConcurrencyLimiter]. */
class GameDealsConcurrencyLimiterConfig {
    /** Maximum requests allowed in flight at once. */
    var permits: Int = 1
}

/**
 * Shared Ktor client plugin that bounds simultaneous in-flight requests through a [Semaphore]: a request
 * acquires a permit before being sent (via the [Send] hook) and releases it once the call completes, so
 * callers past the limit suspend until a permit frees. The reusable counterpart to the ITAD/IGDB
 * module-local limiters — a throughput (concurrency) cap, not a per-interval rate limit.
 */
val GameDealsConcurrencyLimiter = createClientPlugin("GameDealsConcurrencyLimiter", ::GameDealsConcurrencyLimiterConfig) {
    val semaphore = Semaphore(permits = pluginConfig.permits)
    on(Send) { request ->
        semaphore.withPermit { proceed(request) }
    }
}
