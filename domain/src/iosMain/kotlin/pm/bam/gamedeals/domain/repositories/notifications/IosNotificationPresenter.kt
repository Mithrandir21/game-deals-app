package pm.bam.gamedeals.domain.repositories.notifications

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationAction
import platform.UserNotifications.UNNotificationActionOptionForeground
import platform.UserNotifications.UNNotificationActionOptionNone
import platform.UserNotifications.UNNotificationCategory
import platform.UserNotifications.UNNotificationCategoryOptionNone
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import pm.bam.gamedeals.common.navigation.NotificationRoute
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.logging.error

/**
 * iOS [NotificationPresenter] (#7 notification revamp). The mirror of `AndroidNotificationPresenter`: posts
 * one `UNUserNotificationCenter` summary per [AlertKind] per poll (their text comes from [iosAlertSummaries]) and tags
 * each with its [NotificationRoute] key in `userInfo` so the app delegate can route a tap back into the nav
 * graph via `NotificationRouteBus`. iOS has no `InboxStyle`, so the per-game lines are joined into the body.
 * Each summary carries a category ([registerNotificationCategories]) so iOS shows its action buttons.
 */
internal class IosNotificationPresenter(
    private val logger: Logger,
    private val analytics: Analytics,
) : NotificationPresenter {

    override suspend fun present(alerts: List<PendingNotificationAlert>): PresentedAlerts {
        val posted = mutableSetOf<AlertKind>()
        iosAlertSummaries(alerts).forEach { summary ->
            if (post(summary)) posted += summary.kind
            analytics.capture(AnalyticsEvents.NOTIFICATION_SHOWN, mapOf("kind" to summary.analyticsKind, "count" to summary.count))
        }
        return PresentedAlerts(posted = posted)
    }

    /** Posts one summary and waits for iOS to take it; false when it refused, so the alerts stay new for the next poll. */
    private suspend fun post(summary: IosAlertSummary): Boolean {
        val content = UNMutableNotificationContent().apply {
            setTitle(summary.title)
            setBody(summary.body)
            setSound(UNNotificationSound.defaultSound)
            setUserInfo(mapOf<Any?, Any?>(ROUTE_USER_INFO_KEY to summary.route.key))
            // A summary without its own action buttons has no category; tapping still follows the route.
            summary.category?.let { setCategoryIdentifier(it) }
        }
        // Reusing a stable identifier replaces an undelivered summary rather than stacking copies.
        val request = UNNotificationRequest.requestWithIdentifier(summary.identifier, content, trigger = null)
        return suspendCancellableCoroutine { continuation ->
            UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request) { err ->
                if (err != null) error(logger) { "Failed to post '${summary.identifier}' notification: ${err.localizedDescription}" }
                continuation.resume(err == null)
            }
        }
    }
}

/**
 * Registers the action buttons for the two alert summaries. Call once at launch, before any alert is posted;
 * re-registering replaces the set, so calling it on every launch is harmless.
 *  - Waitlist price drops: "View deals" opens the Notifications screen; "Mark as read" marks every ITAD
 *    notification read without opening the app (the app delegate routes it to `markAllNotificationsRead`).
 *  - Followed-series deals: "View series" opens Followed series. There is nothing to mark read: these alerts are
 *    worked out on the device, not stored by ITAD.
 * The default tap still routes via `userInfo[route]`, so these only add choices.
 */
fun registerNotificationCategories() {
    val waitlist = UNNotificationCategory.categoryWithIdentifier(
        identifier = WAITLIST_CATEGORY_ID,
        actions = listOf(
            UNNotificationAction.actionWithIdentifier(VIEW_ACTION_ID, "View deals", UNNotificationActionOptionForeground),
            UNNotificationAction.actionWithIdentifier(MARK_READ_ACTION_ID, "Mark as read", UNNotificationActionOptionNone),
        ),
        intentIdentifiers = emptyList<String>(),
        options = UNNotificationCategoryOptionNone,
    )
    val franchise = UNNotificationCategory.categoryWithIdentifier(
        identifier = FRANCHISE_CATEGORY_ID,
        actions = listOf(
            UNNotificationAction.actionWithIdentifier(VIEW_ACTION_ID, "View series", UNNotificationActionOptionForeground),
        ),
        intentIdentifiers = emptyList<String>(),
        options = UNNotificationCategoryOptionNone,
    )
    UNUserNotificationCenter.currentNotificationCenter().setNotificationCategories(setOf(waitlist, franchise))
}

private const val VIEW_ACTION_ID = "view"

/** Action id of the waitlist alert's "Mark as read" button; the Swift app delegate reads the same literal. */
const val MARK_READ_ACTION_ID = "mark_read"

/** `userInfo` key under which the tap route is stored; the Swift app delegate reads the same literal. */
const val ROUTE_USER_INFO_KEY = "route"
