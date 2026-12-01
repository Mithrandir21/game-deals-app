package pm.bam.gamedeals.domain.repositories.notifications

/**
 * Platform port that posts [PendingNotificationAlert]s to the OS notification tray — Android
 * `NotificationManagerCompat` / iOS `UNUserNotificationCenter`. The concrete implementations live in the
 * app hosts (`:app` / `:iosApp`) because the tap action must deep-link into the host's navigation; the
 * background driver ([NotificationSync] caller) only depends on this interface.
 */
interface NotificationPresenter {
    /** Posts [alerts], one summary per [AlertKind], and says which kinds the phone took. */
    suspend fun present(alerts: List<PendingNotificationAlert>): PresentedAlerts
}

/**
 * What became of the alerts handed to [NotificationPresenter.present], by kind. [posted]: the phone accepted the summary.
 * [suppressed]: deliberately not shown (the user turned notifications off), so they count as handled rather than
 * piling up for later. A kind in neither failed to post and stays new for the next poll.
 */
data class PresentedAlerts(val posted: Set<AlertKind> = emptySet(), val suppressed: Set<AlertKind> = emptySet()) {
    val handled: Set<AlertKind> get() = posted + suppressed
}

/**
 * Alerts one source found new this poll, and how to record them as delivered. Nothing is recorded until [acknowledge],
 * which the poll calls after posting: an alert the phone didn't take (posting failed, or the poll stopped first) comes
 * back on the next poll. A repeat is preferred over a lost alert.
 */
class CollectedAlerts(
    val alerts: List<PendingNotificationAlert>,
    private val record: suspend (delivered: List<PendingNotificationAlert>) -> Unit = {},
) {
    /** Records the alerts of [handledKinds] as delivered, along with whatever else the source keeps; the rest stay new. */
    suspend fun acknowledge(handledKinds: Set<AlertKind>) = record(alerts.filter { it.kind in handledKinds })

    companion object {
        val None = CollectedAlerts(emptyList())
    }
}
