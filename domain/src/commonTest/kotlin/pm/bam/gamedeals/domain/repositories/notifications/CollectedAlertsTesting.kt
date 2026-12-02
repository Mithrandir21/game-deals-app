package pm.bam.gamedeals.domain.repositories.notifications

/** As if the phone posted every alert: records them all as delivered and returns them. */
internal suspend fun CollectedAlerts.deliverAll(): List<PendingNotificationAlert> {
    acknowledge(AlertKind.entries.toSet())
    return alerts
}
