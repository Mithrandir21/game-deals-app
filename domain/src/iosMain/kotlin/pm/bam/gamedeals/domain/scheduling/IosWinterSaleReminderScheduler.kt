package pm.bam.gamedeals.domain.scheduling

import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import pm.bam.gamedeals.common.navigation.NotificationRoute
import pm.bam.gamedeals.domain.repositories.notifications.ROUTE_USER_INFO_KEY
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminderScheduler
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.error

/**
 * A pending local notification under one stable identifier, so re-adding replaces it. It fires without running app
 * code, so a remote disable only takes effect if the app opens or the background check runs first (accepted).
 */
internal class IosWinterSaleReminderScheduler(private val logger: Logger) : WinterSaleReminderScheduler {

    override fun schedule(delayMillis: Long, saleName: String) {
        val content = UNMutableNotificationContent().apply {
            // English only, like the Android title ("The %1$s is on"); the name comes from the sale file.
            setTitle("The $saleName is on")
            setBody("See discounted games from your waitlist, followed series and popular picks.")
            setSound(UNNotificationSound.defaultSound)
            setUserInfo(mapOf<Any?, Any?>(ROUTE_USER_INFO_KEY to NotificationRoute.WinterSaleGuide.key))
        }
        // The interval trigger counts from now, so a wrong device clock can't move the reminder.
        val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval((delayMillis / 1_000.0).coerceAtLeast(1.0), repeats = false)
        val request = UNNotificationRequest.requestWithIdentifier(REMINDER_ID, content, trigger)
        UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request) { err ->
            if (err != null) error(logger) { "Failed to schedule the sale reminder: ${err.localizedDescription}" }
        }
    }

    override fun cancel() {
        UNUserNotificationCenter.currentNotificationCenter().removePendingNotificationRequestsWithIdentifiers(listOf(REMINDER_ID))
    }

    /**
     * Whether iOS still holds the request. A restore onto a new phone brings the saved "scheduled" record back but
     * not the pending request, so without this the reminder would never be re-added there. Only asked before the
     * fire time, so a reminder that has already fired is not added again.
     */
    override suspend fun isPending(): Boolean = suspendCancellableCoroutine { continuation ->
        UNUserNotificationCenter.currentNotificationCenter().getPendingNotificationRequestsWithCompletionHandler { requests ->
            val pending = requests.orEmpty().any { (it as? UNNotificationRequest)?.identifier == REMINDER_ID }
            if (continuation.isActive) continuation.resume(pending)
        }
    }

    private companion object {
        const val REMINDER_ID = "winter_sale_reminder"
    }
}
