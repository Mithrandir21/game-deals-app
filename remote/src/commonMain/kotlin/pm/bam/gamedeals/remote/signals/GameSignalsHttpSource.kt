package pm.bam.gamedeals.remote.signals

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.models.GameSignalsBatch
import pm.bam.gamedeals.domain.source.GameSignalsSource

/**
 * `POST https://gamedeals.bam.pm/api/signals/v1` (`store/site/signals-routes.mjs`). The ids go in the body, not the
 * URL; the Worker uses them for this one answer and keeps nothing about the phone that asked.
 */
internal class GameSignalsHttpSource(private val client: HttpClient) : GameSignalsSource {

    override suspend fun fetch(gameIds: List<String>): GameSignalsBatch {
        require(gameIds.size in 1..GameSignalsSource.MAX_IDS) { "1 to ${GameSignalsSource.MAX_IDS} ids per call" }
        val response: RemoteSignalsResponse = client.post(PATH) {
            contentType(ContentType.Application.Json)
            setBody(RemoteSignalsRequest(gameIds))
        }.body()
        return GameSignalsBatch(
            // Each game is read on its own: one game of the wrong shape is dropped, not the whole answer.
            games = response.games.mapNotNull { (id, element) ->
                runCatching { gameJson.decodeFromJsonElement(RemoteGameSignals.serializer(), element) }.getOrNull()?.toDomain(id)
            },
            pending = response.pending,
        )
    }

    private companion object {
        const val PATH = "/api/signals/v1"
        val gameJson = Json { ignoreUnknownKeys = true }
    }
}

@Serializable
internal data class RemoteSignalsRequest(@SerialName("ids") val ids: List<String>)

@Serializable
internal data class RemoteSignalsResponse(
    @SerialName("games") val games: Map<String, JsonElement> = emptyMap(),
    @SerialName("pending") val pending: List<String> = emptyList(),
)

@Serializable
internal data class RemoteGameSignals(
    @SerialName("updated") val updated: Long,
    @SerialName("weeklyMaxCut") val weeklyMaxCut: List<Int> = emptyList(),
    @SerialName("review") val review: RemoteSignalsReview? = null,
    @SerialName("players") val players: RemoteSignalsPlayers? = null,
    @SerialName("waitlisted") val waitlisted: Int? = null,
    @SerialName("collected") val collected: Int? = null,
    @SerialName("rank") val rank: Int? = null,
    @SerialName("tags") val tags: List<String> = emptyList(),
    @SerialName("developer") val developer: String? = null,
    @SerialName("releaseYear") val releaseYear: Int? = null,
    @SerialName("steamAppId") val steamAppId: Int? = null,
    @SerialName("devices") val devices: RemoteDeviceRatings? = null,
) {
    fun toDomain(gameId: String) = GameSignals(
        gameId = gameId,
        updatedEpochMs = updated,
        weeklyMaxCut = weeklyMaxCut.map { it.coerceIn(0, 100) },
        reviewScore = review?.score,
        reviewCount = review?.count,
        reviewSource = review?.source,
        playersRecent = players?.recent,
        playersPeak = players?.peak,
        waitlisted = waitlisted,
        collected = collected,
        rank = rank,
        tags = tags,
        developer = developer,
        releaseYear = releaseYear,
        steamAppId = steamAppId,
        devices = devices?.toDomain(),
    )
}

/** Valve's codes per device (0 not tested, 1 Unsupported, 2 Playable/Compatible, 3 Verified); see device-ratings.mjs. */
@Serializable
internal data class RemoteDeviceRatings(
    @SerialName("deck") val deck: Int = 0,
    @SerialName("steamOs") val steamOs: Int = 0,
    @SerialName("machine") val machine: Int = 0,
    @SerialName("frame") val frame: Int = 0,
    @SerialName("linux") val linux: Boolean = false,
    @SerialName("baseGame") val baseGame: Boolean = false,
    /** Steam lists a Mac version; absent from ratings the Worker saved before it kept this. */
    @SerialName("mac") val mac: Boolean = false,
) {
    fun toDomain() = DeviceRatings(
        deck = DeviceRating.fromCode(deck),
        steamOs = DeviceRating.fromCode(steamOs),
        machine = DeviceRating.fromCode(machine),
        frame = DeviceRating.fromCode(frame),
        nativeLinux = linux,
        fromBaseGame = baseGame,
        mac = mac,
    )
}

@Serializable
internal data class RemoteSignalsReview(
    @SerialName("score") val score: Int? = null,
    @SerialName("count") val count: Int? = null,
    @SerialName("source") val source: String? = null,
)

@Serializable
internal data class RemoteSignalsPlayers(
    @SerialName("recent") val recent: Int? = null,
    @SerialName("day") val day: Int? = null,
    @SerialName("week") val week: Int? = null,
    @SerialName("peak") val peak: Int? = null,
)
