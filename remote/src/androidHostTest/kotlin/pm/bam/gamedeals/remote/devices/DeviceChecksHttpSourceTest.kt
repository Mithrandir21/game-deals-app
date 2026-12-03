package pm.bam.gamedeals.remote.devices

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import pm.bam.gamedeals.domain.models.DeviceCheck
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.remote.logic.RemoteBuildType
import pm.bam.gamedeals.remote.logic.RemoteBuildUtilImpl
import pm.bam.gamedeals.remote.logic.gameDealsHttpClient

class DeviceChecksHttpSourceTest {

    private val id = "018d937f-07c2-7155-b6e2-f5f9b3c5b7a5"

    private fun source(status: HttpStatusCode, body: String, seen: MutableList<HttpRequestData> = mutableListOf()) =
        DeviceChecksHttpSource(
            gameDealsHttpClient(
                json = Json { ignoreUnknownKeys = true },
                buildUtil = RemoteBuildUtilImpl(RemoteBuildType.RELEASE),
                baseUrl = "https://gamedeals.bam.pm",
                engine = MockEngine { request ->
                    seen += request
                    respond(body, status, headersOf(HttpHeaders.ContentType, "application/json"))
                },
            ),
        )

    @Test
    fun asks_by_itad_id_and_reads_the_checks() = runTest {
        val seen = mutableListOf<HttpRequestData>()
        val body = """{"items": [{"token": "DefaultConfigurationIsPerformant", "type": 4}, {"token": "X", "type": 2}], "baseGame": true, "later": 1}"""

        val checks = source(HttpStatusCode.OK, body, seen).fetch(id)

        assertEquals(DeviceChecks(listOf(DeviceCheck("DefaultConfigurationIsPerformant", 4), DeviceCheck("X", 2)), fromBaseGame = true), checks)
        assertEquals(HttpMethod.Get, seen.single().method)
        assertEquals("https://gamedeals.bam.pm/api/device-checks/v1?id=$id", seen.single().url.toString())
    }

    @Test
    fun a_game_not_checked_yet_is_null() = runTest {
        assertNull(source(HttpStatusCode.NotFound, """{"error": "not checked"}""").fetch(id))
    }

    @Test
    fun other_failures_throw() = runTest {
        val failure = runCatching { source(HttpStatusCode.ServiceUnavailable, """{"error": "unavailable"}""").fetch(id) }
        assertTrue(failure.isFailure)
    }
}
