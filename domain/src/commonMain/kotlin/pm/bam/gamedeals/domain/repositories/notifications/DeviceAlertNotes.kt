package pm.bam.gamedeals.domain.repositories.notifications

import kotlin.coroutines.cancellation.CancellationException
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.counted
import pm.bam.gamedeals.domain.models.runsOnNoneOf
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

/**
 * Marks the games in [alerts] that are known not to run on any of the user's devices ([runsOnNoneOf]), using only ratings
 * this phone already has on disk: the background poll makes no extra calls for this. Waitlist, bundle and giveaway alerts
 * get a note; followed-series alerts don't. Nothing is filtered, and with the feature off, no devices picked or nothing
 * known, the alerts come back unchanged.
 */
internal suspend fun annotateDeviceNotes(alerts: List<PendingNotificationAlert>, devices: DeviceRatingsRepository?): List<PendingNotificationAlert> {
    if (devices == null || alerts.isEmpty() || !devices.isEnabled()) return alerts
    return try {
        val mine = devices.getMyDevices()
        if (mine.isEmpty()) return alerts
        val ids = alerts.flatMap { it.notableGameIds() }.distinct()
        if (ids.isEmpty()) return alerts
        val notFor = devices.knownRatings(ids).filterValues { it.runsOnNoneOf(mine) }.keys
        if (notFor.isEmpty()) return alerts
        // Mac isn't named: a game without a Mac version on record may still have one. While SteamOS stands for Linux PCs too,
        // the note says both, as the picker does.
        val named = mine.counted() - PlayDevice.Mac + (if (PlayDevice.SteamOs in mine && !devices.areComputersOffered()) setOf(PlayDevice.LinuxPc) else emptySet())
        val ordered = PlayDevice.entries.filter { it in named }
        alerts.map { alert ->
            val games = alert.notableGameIds().filter { it in notFor }.toSet()
            if (games.isEmpty()) alert else alert.copy(deviceNote = DeviceNote(games, ordered))
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Throwable) {
        alerts // A note is never worth losing an alert over.
    }
}

private fun PendingNotificationAlert.notableGameIds(): List<String> = when (kind) {
    AlertKind.WAITLIST -> games.map { it.gameId }
    AlertKind.WAITLIST_BUNDLE, AlertKind.WAITLIST_GIVEAWAY -> listOfNotNull(gameId)
    AlertKind.FOLLOWED_SERIES -> emptyList()
}

/** The devices [gameId] is noted as not for in any of these alerts, or null. */
fun List<PendingNotificationAlert>.devicesNotFor(gameId: String?): List<PlayDevice>? =
    gameId?.let { id -> firstNotNullOfOrNull { alert -> alert.deviceNote?.takeIf { id in it.gameIds }?.devices } }

/** What a note calls [devices]: one name, SteamOS and Linux PCs together, or null for "your devices". */
enum class DeviceNoteName {
    Deck, SteamOs, LinuxPc, SteamOsAndLinux, SteamMachine;

    companion object {
        fun of(devices: List<PlayDevice>): DeviceNoteName? = when (devices.toSet()) {
            setOf(PlayDevice.SteamDeck) -> Deck
            setOf(PlayDevice.SteamOs) -> SteamOs
            setOf(PlayDevice.LinuxPc) -> LinuxPc
            setOf(PlayDevice.SteamOs, PlayDevice.LinuxPc) -> SteamOsAndLinux
            setOf(PlayDevice.SteamMachine) -> SteamMachine
            else -> null
        }
    }
}

/** The iPhone's English note: "not for Deck", or "not for your devices" with more than one. */
internal fun deviceNoteText(devices: List<PlayDevice>): String = "not for " + when (DeviceNoteName.of(devices)) {
    DeviceNoteName.Deck -> "Deck"
    DeviceNoteName.SteamOs -> "SteamOS"
    DeviceNoteName.LinuxPc -> "Linux PC"
    DeviceNoteName.SteamOsAndLinux -> "SteamOS / Linux"
    DeviceNoteName.SteamMachine -> "Steam Machine"
    null -> "your devices"
}
