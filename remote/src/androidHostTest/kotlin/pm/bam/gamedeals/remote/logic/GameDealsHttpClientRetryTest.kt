package pm.bam.gamedeals.remote.logic

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GameDealsHttpClientRetryTest {

    private var calls = 0

    // The first attempt hangs past the 30-second request timeout; any later attempt answers at once.
    private fun TestScope.client(transientRetries: Boolean) = gameDealsHttpClient(
        json = Json,
        buildUtil = RemoteBuildUtilImpl(RemoteBuildType.RELEASE),
        baseUrl = "https://example.test/",
        engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = StandardTestDispatcher(testScheduler)
                addHandler {
                    calls++
                    if (calls == 1) delay(60_000)
                    respond("ok")
                }
            },
        ),
        retryOnTooManyRequests = !transientRetries,
        retryOnTransientFailures = transientRetries,
        maxRetries = 1,
    )

    @Test
    fun a_timed_out_attempt_is_retried_when_transient_retries_are_on() = runTest {
        assertEquals("ok", client(transientRetries = true).get("games").bodyAsText())
        assertEquals(2, calls)
    }

    @Test
    fun a_timed_out_attempt_is_not_retried_with_only_429_retries() = runTest {
        val failure = runCatching { client(transientRetries = false).get("games") }.exceptionOrNull()

        assertTrue("$failure", failure is HttpRequestTimeoutException)
        assertEquals(1, calls)
    }
}
