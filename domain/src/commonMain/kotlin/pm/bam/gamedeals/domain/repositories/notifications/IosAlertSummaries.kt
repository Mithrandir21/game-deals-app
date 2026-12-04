package pm.bam.gamedeals.domain.repositories.notifications

import pm.bam.gamedeals.common.navigation.NotificationRoute
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.mergedByGameId

/**
 * One tray summary the iOS app posts for one [AlertKind]: what the alert says and where a tap goes. iOS has no
 * `InboxStyle`, so the per-game lines are joined into [body]. Only `IosNotificationPresenter` (iosMain) uses this; it
 * sits in common code so every platform's test run, CI included, checks the alert text, not only the Mac.
 */
internal data class IosAlertSummary(
    val kind: AlertKind,
    /** Stable, so a new summary replaces an undelivered one instead of stacking copies. */
    val identifier: String,
    val title: String,
    val body: String,
    val route: NotificationRoute,
    /** The action-button set registered for this summary; null when it has none (a tap still follows [route]). */
    val category: String?,
    /** For the shown event: the summary's name and how many entries it lists. */
    val analyticsKind: String,
    val count: Int,
)

/** The summaries for one poll's [alerts], in posting order: waitlist, followed series, bundles, giveaways. */
internal fun iosAlertSummaries(alerts: List<PendingNotificationAlert>): List<IosAlertSummary> {
    val byKind = alerts.groupBy { it.kind }
    return listOfNotNull(
        byKind[AlertKind.WAITLIST]?.let { waitlistAlerts ->
            // One line per game: a game that dropped several times this poll collapses to its cheapest deal.
            val games = waitlistAlerts.flatMap { it.games }.mergedByGameId()
            IosAlertSummary(
                kind = AlertKind.WAITLIST,
                identifier = "waitlist_summary",
                title = "Waitlist price drops",
                body = summaryBody(games.map { it.alertLine() + waitlistAlerts.noteFor(it.gameId) }, fallback = "${waitlistAlerts.size} new deals"),
                route = NotificationRoute.Notifications,
                category = WAITLIST_CATEGORY_ID,
                analyticsKind = "waitlist",
                count = games.size,
            )
        },
        byKind[AlertKind.FOLLOWED_SERIES]?.let { franchiseAlerts ->
            // Each followed-series alert's title already self-describes ("X is Y% off in Z"); one line per game.
            val games = franchiseAlerts.distinctBy { it.gameId }
            IosAlertSummary(
                kind = AlertKind.FOLLOWED_SERIES,
                identifier = "franchise_summary",
                title = "Followed-series deals",
                body = summaryBody(games.map { it.title }, fallback = "${franchiseAlerts.size} new deals"),
                route = NotificationRoute.FollowedSeries,
                category = FRANCHISE_CATEGORY_ID,
                analyticsKind = "franchise",
                count = games.size,
            )
        },
        // Bundle watch: one summary for bundles, one for giveaways; each alert's title self-describes.
        byKind[AlertKind.WAITLIST_BUNDLE]?.let { bundleAlerts ->
            IosAlertSummary(
                kind = AlertKind.WAITLIST_BUNDLE,
                identifier = "bundle_watch_bundles",
                title = "Waitlisted games in bundles",
                body = summaryBody(bundleAlerts.map { it.title + bundleAlerts.noteFor(it.gameId) }.distinct(), fallback = "${bundleAlerts.size} new bundles"),
                route = NotificationRoute.Bundles,
                category = null,
                analyticsKind = "bundle_watch_bundles",
                count = bundleAlerts.size,
            )
        },
        byKind[AlertKind.WAITLIST_GIVEAWAY]?.let { giveawayAlerts ->
            IosAlertSummary(
                kind = AlertKind.WAITLIST_GIVEAWAY,
                identifier = "bundle_watch_giveaways",
                title = "Waitlisted games for free",
                body = summaryBody(giveawayAlerts.map { it.title + giveawayAlerts.noteFor(it.gameId) }.distinct(), fallback = "${giveawayAlerts.size} new giveaways"),
                route = NotificationRoute.Giveaways,
                category = null,
                analyticsKind = "bundle_watch_giveaways",
                count = giveawayAlerts.size,
            )
        },
    )
}

/** The action-button sets `registerNotificationCategories` (iosMain) registers. */
internal const val WAITLIST_CATEGORY_ID = "waitlist_alert"
internal const val FRANCHISE_CATEGORY_ID = "franchise_alert"

/** Lines past this are summed up as "+N more", matching the Android summary. */
internal const val MAX_IOS_ALERT_LINES = 6

private fun summaryBody(lines: List<String>, fallback: String): String = when {
    lines.isEmpty() -> fallback
    lines.size <= MAX_IOS_ALERT_LINES -> lines.joinToString("\n")
    else -> (lines.take(MAX_IOS_ALERT_LINES) + "+${lines.size - MAX_IOS_ALERT_LINES} more").joinToString("\n")
}

/** " · not for Deck" when the poll noted [gameId] as not running on the user's devices; else nothing. */
private fun List<PendingNotificationAlert>.noteFor(gameId: String?): String =
    devicesNotFor(gameId)?.let { " · " + deviceNoteText(it) } ?: ""

private fun NotificationDealGame.alertLine(): String {
    val best = bestDeal
    return if (best != null) "$title · -${best.cutPercent}% · ${best.salePriceDenominated}" else "$title · deal expired"
}
