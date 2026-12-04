package pm.bam.gamedeals.domain.repositories.notifications

import kotlin.coroutines.cancellation.CancellationException
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

/**
 * Marks the games in [alerts] that Valve rated Unsupported on every one of the user's devices (Steam Deck and Linux),
 * using only ratings this phone already has on disk: the background poll makes no extra calls for this. Waitlist,
 * bundle and giveaway alerts get a note; followed-series alerts don't. Nothing is filtered, and with the feature off,
 * no devices picked or nothing known, the alerts come back unchanged.
 */
internal suspend fun annotateDeviceNotes(alerts: List<PendingNotificationAlert>, devices: DeviceRatingsRepository?): List<PendingNotificationAlert> {
    if (devices == null || alerts.isEmpty() || !devices.isEnabled()) return alerts
    return try {
        val mine = devices.getMyDevices()
        if (mine.isEmpty()) return alerts
        val ids = alerts.flatMap { it.notableGameIds() }.distinct()
        if (ids.isEmpty()) return alerts
        val notFor = devices.knownRatings(ids).filterValues { it.unsupportedOnAll(mine) }.keys
        if (notFor.isEmpty()) return alerts
        val ordered = ValveDevice.pickable.filter { it in mine }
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
fun List<PendingNotificationAlert>.devicesNotFor(gameId: String?): List<ValveDevice>? =
    gameId?.let { id -> firstNotNullOfOrNull { alert -> alert.deviceNote?.takeIf { id in it.gameIds }?.devices } }

/** The iPhone's English note: "not for Deck", or "not for your devices" with more than one. */
internal fun deviceNoteText(devices: List<ValveDevice>): String = "not for " + when (devices.singleOrNull()) {
    ValveDevice.SteamDeck -> "Deck"
    ValveDevice.SteamOsLinux -> "SteamOS / Linux"
    ValveDevice.SteamMachine -> "Steam Machine"
    ValveDevice.SteamFrame -> "Steam Frame"
    null -> "your devices"
}
