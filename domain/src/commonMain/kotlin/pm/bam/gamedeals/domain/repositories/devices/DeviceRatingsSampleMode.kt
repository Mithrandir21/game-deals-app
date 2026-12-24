package pm.bam.gamedeals.domain.repositories.devices

import kotlin.coroutines.cancellation.CancellationException
import kotlin.math.absoluteValue
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import pm.bam.gamedeals.common.version.AppInfo
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.storage.getNullable
import pm.bam.gamedeals.common.storage.save
import pm.bam.gamedeals.domain.models.DeviceCheck
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings

/**
 * Developer switch: give every game made-up device ratings and Deck checks (stable per game), so the Steam Deck and
 * Linux screens can be reviewed on a test phone before the Worker serves real ones. Set from the developer screen
 * (debug builds only), and [isOn] is gated on [AppInfo.isDebug] as well, so a release build never shows sample data.
 */
interface DeviceRatingsSampleMode {
    fun observe(): Flow<Boolean>
    suspend fun isOn(): Boolean
    suspend fun set(on: Boolean)
}

internal class DeviceRatingsSampleModeImpl(private val storage: Storage, private val appInfo: AppInfo) : DeviceRatingsSampleMode {

    private val stored = MutableStateFlow<Boolean?>(null)

    override fun observe(): Flow<Boolean> = stored
        .onStart { if (stored.value == null) stored.value = load() }
        .filterNotNull()
        .map { it && appInfo.isDebug }

    override suspend fun isOn(): Boolean {
        if (!appInfo.isDebug) return false
        return stored.value ?: load().also { stored.value = it }
    }

    override suspend fun set(on: Boolean) {
        if (on) storage.save(SAMPLE_KEY, true) else storage.remove(SAMPLE_KEY)
        stored.value = on
    }

    private suspend fun load(): Boolean = try {
        storage.getNullable<Boolean>(SAMPLE_KEY) == true
    } catch (error: CancellationException) {
        throw error
    } catch (_: Throwable) {
        false
    }

    private companion object {
        const val SAMPLE_KEY = "device_ratings_sample"
    }
}

/** Made-up ratings for [gameId], the same every time, with every rating and combination turning up across a list. */
internal fun sampleDeviceRatings(gameId: String): DeviceRatings {
    val seed = gameId.hashCode().absoluteValue
    val deck = listOf(Verified, Verified, Playable, Playable, Unsupported, NotTested)[seed % 6]
    val steamOs: DeviceRating = when (deck) {
        Unsupported -> if (seed % 4 == 0) Playable else Unsupported
        NotTested -> NotTested
        else -> Playable
    }
    val machine = listOf(Verified, Playable, Unsupported, NotTested)[(seed / 7) % 4]
    val frame = listOf(NotTested, NotTested, Verified, Unsupported)[(seed / 11) % 4]
    return DeviceRatings(deck, steamOs, machine, frame, nativeLinux = (seed / 13) % 4 == 0, fromBaseGame = (seed / 17) % 9 == 0, mac = (seed / 19) % 3 == 0)
}

/** Made-up Deck checks that match [sampleDeviceRatings]'s Deck rating. */
internal fun sampleDeviceChecks(gameId: String): DeviceChecks = when (sampleDeviceRatings(gameId).deck) {
    Verified -> DeviceChecks(
        listOf(
            DeviceCheck("DefaultControllerConfigFullyFunctional", 4),
            DeviceCheck("ControllerGlyphsMatchDeckDevice", 4),
            DeviceCheck("InterfaceTextIsLegible", 4),
            DeviceCheck("DefaultConfigurationIsPerformant", 4),
        ),
    )
    Playable -> DeviceChecks(
        listOf(
            DeviceCheck("DefaultConfigurationIsPerformant", 4),
            DeviceCheck("InterfaceTextIsNotLegible", 3),
            DeviceCheck("TextInputDoesNotAutomaticallyInvokesKeyboard", 3),
            DeviceCheck("ExternalControllersNotSupportedPrimaryPlayer", 1),
        ),
    )
    Unsupported -> DeviceChecks(listOf(DeviceCheck("UnsupportedAntiCheatConfiguration", 2)))
    NotTested -> DeviceChecks(emptyList())
}
