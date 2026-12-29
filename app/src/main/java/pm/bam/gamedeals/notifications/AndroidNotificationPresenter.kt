package pm.bam.gamedeals.notifications

import android.annotation.SuppressLint
import pm.bam.gamedeals.domain.repositories.notifications.DeviceNoteName
import pm.bam.gamedeals.domain.repositories.notifications.devicesNotFor
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.R
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.mergedByGameId
import pm.bam.gamedeals.domain.repositories.notifications.NotificationPresenter
import pm.bam.gamedeals.domain.repositories.notifications.AlertKind
import pm.bam.gamedeals.domain.repositories.notifications.PendingNotificationAlert
import pm.bam.gamedeals.domain.repositories.notifications.PresentedAlerts
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents

internal const val EXTRA_NOTIFICATION_ROUTE = "extra_notification_route"
internal const val ROUTE_NOTIFICATIONS = "notifications"
internal const val ROUTE_FOLLOWED_SERIES = "followed_series"
internal const val ROUTE_BUNDLES = "bundles"
internal const val ROUTE_GIVEAWAYS = "giveaways"

/** Tray id of the bundled waitlist summary; [NotificationActionReceiver] dismisses it after "Mark as read". */
internal const val WAITLIST_SUMMARY_ID = Int.MIN_VALUE
private const val FRANCHISE_SUMMARY_ID = Int.MIN_VALUE + 1
// Int.MIN_VALUE + 2 is the Winter Sale reminder.
internal const val BUNDLE_WATCH_BUNDLES_ID = Int.MIN_VALUE + 3
internal const val BUNDLE_WATCH_GIVEAWAYS_ID = Int.MIN_VALUE + 4

/** Cap the per-game lines listed in an expanded notification so the tray text stays readable. */
private const val MAX_GAME_LINES = 6

/**
 * Android [NotificationPresenter] (#7 notification revamp). Posts **at most two** tray notifications per
 * poll — one bundled summary per path — instead of one per alert:
 *  - a **waitlist** summary listing the newly-dropped waitlisted games (tap → Notifications list), and
 *  - a **followed-franchise** summary listing the newly-on-sale franchise games (tap → Followed-series).
 *
 * This is the de-spam fix: the franchise path used to fan out one tray notification per on-sale game.
 * Each summary also carries action buttons: "View deals" + "Mark as read" on the waitlist summary (the latter
 * handled in the background by [NotificationActionReceiver]), "View series" on the franchise summary. There is
 * nothing to mark read for the franchise path: those alerts are worked out on the device, not stored by ITAD.
 * Lives in `:app` because the tap [PendingIntent] must target [MainActivity].
 */
internal class AndroidNotificationPresenter(
    private val context: Context,
    private val analytics: Analytics,
) : NotificationPresenter {

    private val manager = NotificationManagerCompat.from(context)

    init {
        manager.createNotificationChannel(
            NotificationChannelCompat.Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_DEFAULT)
                .setName(context.getString(R.string.notification_channel_waitlist))
                .build()
        )
    }

    override suspend fun present(alerts: List<PendingNotificationAlert>): PresentedAlerts {
        val kinds = alerts.map { it.kind }.toSet()
        // Turned off by the user: nothing to post, and nothing to save up for when they turn them back on.
        if (alerts.isEmpty() || !manager.areNotificationsEnabled()) return PresentedAlerts(suppressed = kinds)
        val posted = mutableSetOf<AlertKind>()
        val byKind = alerts.groupBy { it.kind }
        val waitlistAlerts = byKind[AlertKind.WAITLIST].orEmpty()
        val franchiseAlerts = byKind[AlertKind.FOLLOWED_SERIES].orEmpty()
        try {
            if (waitlistAlerts.isNotEmpty()) {
                // One line per game — a game that dropped several times this poll is collapsed to its
                // cheapest deal across all those drops (else it floods the MAX_GAME_LINES budget).
                val games = waitlistAlerts.flatMap { it.games }.mergedByGameId()
                notifySummary(
                    id = WAITLIST_SUMMARY_ID,
                    title = context.getString(R.string.notification_waitlist_summary_title),
                    lines = games.map { it.toLine() + waitlistAlerts.noteFor(it.gameId) },
                    fallbackText = context.getString(R.string.notification_summary_text, waitlistAlerts.size),
                    contentIntent = routeIntent(ROUTE_NOTIFICATIONS, WAITLIST_SUMMARY_ID),
                    actions = listOf(
                        context.getString(R.string.notification_action_view_deals) to routeIntent(ROUTE_NOTIFICATIONS, WAITLIST_SUMMARY_ID),
                        context.getString(R.string.notification_action_mark_read) to markAllReadIntent(),
                    ),
                )
                analytics.capture(AnalyticsEvents.NOTIFICATION_SHOWN, mapOf("kind" to "waitlist", "count" to games.size))
                posted += AlertKind.WAITLIST
            }
            if (franchiseAlerts.isNotEmpty()) {
                // Each franchise alert's title already self-describes ("X is Y% off in Z"). One line per
                // game — a game followed via two franchises would otherwise produce two lines.
                val franchiseGames = franchiseAlerts.distinctBy { it.gameId }
                notifySummary(
                    id = FRANCHISE_SUMMARY_ID,
                    title = context.getString(R.string.notification_franchise_summary_title),
                    lines = franchiseGames.map { it.title },
                    fallbackText = context.getString(R.string.notification_summary_text, franchiseAlerts.size),
                    contentIntent = routeIntent(ROUTE_FOLLOWED_SERIES, FRANCHISE_SUMMARY_ID),
                    actions = listOf(
                        context.getString(R.string.notification_action_view_series) to routeIntent(ROUTE_FOLLOWED_SERIES, FRANCHISE_SUMMARY_ID),
                    ),
                )
                analytics.capture(AnalyticsEvents.NOTIFICATION_SHOWN, mapOf("kind" to "franchise", "count" to franchiseGames.size))
                posted += AlertKind.FOLLOWED_SERIES
            }
            // Bundle watch: one summary for bundles (tap → Bundles), one for giveaways (tap → Giveaways). Each
            // alert's title self-describes ("Hades is in Humble Choice, from $11.99").
            byKind[AlertKind.WAITLIST_BUNDLE]?.let { bundleAlerts ->
                notifySummary(
                    id = BUNDLE_WATCH_BUNDLES_ID,
                    title = context.getString(R.string.notification_bundle_watch_bundles_title),
                    lines = bundleAlerts.map { it.title + bundleAlerts.noteFor(it.gameId) }.distinct(),
                    fallbackText = context.getString(R.string.notification_summary_text, bundleAlerts.size),
                    contentIntent = routeIntent(ROUTE_BUNDLES, BUNDLE_WATCH_BUNDLES_ID),
                    actions = emptyList(),
                )
                analytics.capture(AnalyticsEvents.NOTIFICATION_SHOWN, mapOf("kind" to "bundle_watch_bundles", "count" to bundleAlerts.size))
                posted += AlertKind.WAITLIST_BUNDLE
            }
            byKind[AlertKind.WAITLIST_GIVEAWAY]?.let { giveawayAlerts ->
                notifySummary(
                    id = BUNDLE_WATCH_GIVEAWAYS_ID,
                    title = context.getString(R.string.notification_bundle_watch_giveaways_title),
                    lines = giveawayAlerts.map { it.title + giveawayAlerts.noteFor(it.gameId) }.distinct(),
                    fallbackText = context.getString(R.string.notification_summary_text, giveawayAlerts.size),
                    contentIntent = routeIntent(ROUTE_GIVEAWAYS, BUNDLE_WATCH_GIVEAWAYS_ID),
                    actions = emptyList(),
                )
                analytics.capture(AnalyticsEvents.NOTIFICATION_SHOWN, mapOf("kind" to "bundle_watch_giveaways", "count" to giveawayAlerts.size))
                posted += AlertKind.WAITLIST_GIVEAWAY
            }
        } catch (_: SecurityException) {
            // POST_NOTIFICATIONS revoked between the check and notify(): the rest count as turned off.
            return PresentedAlerts(posted = posted, suppressed = kinds - posted)
        }
        return PresentedAlerts(posted = posted)
    }

    // POST_NOTIFICATIONS is guarded by present(): it bails on !areNotificationsEnabled() and wraps the
    // calls below in a SecurityException catch. Lint can't see across that call frame, so suppress here.
    @SuppressLint("MissingPermission")
    private fun notifySummary(
        id: Int,
        title: String,
        lines: List<String>,
        fallbackText: String,
        contentIntent: PendingIntent,
        actions: List<Pair<String, PendingIntent>>,
    ) {
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
        actions.forEach { (label, intent) -> builder.addAction(0, label, intent) }
        when {
            lines.isEmpty() -> builder.setContentText(fallbackText)
            lines.size == 1 -> builder.setContentText(lines.first())
            else -> {
                builder.setContentText(lines.first())
                val style = NotificationCompat.InboxStyle().setBigContentTitle(title)
                lines.take(MAX_GAME_LINES).forEach { style.addLine(it) }
                if (lines.size > MAX_GAME_LINES) {
                    style.setSummaryText(context.getString(R.string.notification_more_games, lines.size - MAX_GAME_LINES))
                }
                builder.setStyle(style)
            }
        }
        manager.notify(id, builder.build())
    }

    /** " · not for Deck" when the poll noted [gameId] as not running on the user's devices (Steam Deck and Linux). */
    private fun List<PendingNotificationAlert>.noteFor(gameId: String?): String {
        val devices = devicesNotFor(gameId) ?: return ""
        val device = when (DeviceNoteName.of(devices)) {
            DeviceNoteName.Deck -> context.getString(R.string.notification_device_deck)
            DeviceNoteName.SteamOs -> context.getString(R.string.notification_device_steamos_only)
            DeviceNoteName.LinuxPc -> context.getString(R.string.notification_device_linux)
            DeviceNoteName.SteamOsAndLinux -> context.getString(R.string.notification_device_steamos)
            DeviceNoteName.SteamMachine -> context.getString(R.string.notification_device_machine)
            null -> context.getString(R.string.notification_device_yours)
        }
        return context.getString(R.string.notification_not_for_device, device)
    }

    private fun NotificationDealGame.toLine(): String {
        val best = bestDeal
        return if (best != null) {
            context.getString(R.string.notification_game_line, title, best.cutPercent, best.salePriceDenominated)
        } else {
            context.getString(R.string.notification_game_line_expired, title)
        }
    }

    private fun routeIntent(route: String, requestCode: Int): PendingIntent =
        PendingIntent.getActivity(context, requestCode, notificationRouteIntent(context, route), PENDING_FLAGS)

    private fun markAllReadIntent(): PendingIntent {
        val intent = Intent(context, NotificationActionReceiver::class.java).setAction(ACTION_MARK_ALL_READ)
        return PendingIntent.getBroadcast(context, WAITLIST_SUMMARY_ID, intent, PENDING_FLAGS)
    }

    companion object {
        const val CHANNEL_ID = "itad_waitlist"
        private const val PENDING_FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    }
}

/** What a summary's tap opens: the app, routed to [route] (read back by [toNotificationRoute]). */
internal fun notificationRouteIntent(context: Context, route: String): Intent = Intent(context, MainActivity::class.java).apply {
    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_NEW_TASK
    putExtra(EXTRA_NOTIFICATION_ROUTE, route)
}
