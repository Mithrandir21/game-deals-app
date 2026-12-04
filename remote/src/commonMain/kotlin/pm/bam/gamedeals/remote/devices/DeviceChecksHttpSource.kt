package pm.bam.gamedeals.remote.devices

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import pm.bam.gamedeals.domain.models.DeviceCheck
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.source.DeviceChecksSource

/**
 * `GET https://gamedeals.bam.pm/api/device-checks/v1?id=<ITAD id>` (`store/site/device-ratings.mjs`): Valve's checks
 * behind a game's Steam Deck rating, from the Worker's database. The Worker keeps nothing about the phone that asked.
 */
internal class DeviceChecksHttpSource(private val client: HttpClient) : DeviceChecksSource {

    override suspend fun fetch(gameId: String): DeviceChecks? {
        // The client turns error statuses into exceptions; 404 means "not checked yet", not a failure.
        val body: RemoteDeviceChecks = try {
            client.get(PATH) { parameter("id", gameId) }.body()
        } catch (notFound: ClientRequestException) {
            if (notFound.response.status == HttpStatusCode.NotFound) return null
            throw notFound
        }
        return DeviceChecks(items = body.items.map { DeviceCheck(it.token, it.type) }, fromBaseGame = body.baseGame)
    }

    private companion object {
        const val PATH = "/api/device-checks/v1"
    }
}

@Serializable
internal data class RemoteDeviceChecks(
    @SerialName("items") val items: List<RemoteDeviceCheck> = emptyList(),
    @SerialName("baseGame") val baseGame: Boolean = false,
)

@Serializable
internal data class RemoteDeviceCheck(
    @SerialName("token") val token: String,
    @SerialName("type") val type: Int,
)
