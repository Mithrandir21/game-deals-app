package pm.bam.gamedeals.domain.scheduling

import kotlinx.coroutines.CancellationException
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import pm.bam.gamedeals.domain.repositories.bundlewatch.BundleWatchChecker
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.domain.repositories.franchise.FollowedFranchiseChecker
import pm.bam.gamedeals.domain.repositories.notifications.NotificationPresenter
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSettings
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSync
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.debug
import pm.bam.gamedeals.logging.error

/**
 * Registers the `BGTaskScheduler` launch handler for the periodic notification poll. The iOS app delegate must
 * call this once at launch (before launch completes, as iOS requires) — including background launches, where the
 * Compose entry point that normally starts Koin doesn't run, so the delegate starts Koin first.
 *
 * The handler drives the shared [runNotificationPoll] through [BackgroundPollRun]: opted out, it neither polls nor re-arms
 * the one-shot BGAppRefresh request.
 */
fun registerNotificationBackgroundPoll() = NotificationBackgroundPoll.register()

private object NotificationBackgroundPoll {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    fun register() {
        val logger = KoinPlatform.getKoin().get<Logger>()
        val registered = BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(NOTIFICATION_POLL_TASK_ID, null) { task ->
            if (task != null) handle(task)
        }
        debug(logger) { "Registered BGAppRefresh handler ($NOTIFICATION_POLL_TASK_ID): $registered" }
    }

    private fun handle(task: BGTask) {
        val koin = KoinPlatform.getKoin()
        val logger = koin.get<Logger>()
        val run = BackgroundPollRun(
            optedIn = { koin.get<NotificationSettings>().isEnabled() },
            reschedule = { koin.get<NotificationScheduler>().schedule() },
            poll = {
                runNotificationPoll(koin.get<NotificationSync>(), koin.get<FollowedFranchiseChecker>(), koin.get<NotificationPresenter>(), koin.get<WinterSaleReminder>(), koin.get<BundleWatchChecker>(), koin.get<FeatureFlags>(), koin.get<DeviceRatingsRepository>())
            },
            onFailure = { error(logger, it) { "Background notification poll failed." } },
        )
        val job = run.launchIn(scope) { success -> task.setTaskCompletedWithSuccess(success) }
        task.expirationHandler = { job.cancel() }
    }
}

/**
 * One run of the BGTask. Opted out, it neither polls nor re-arms; opted in, it re-arms first, so an expired run still leaves
 * the next one scheduled. [launchIn] reports the outcome exactly once: a failed or cancelled poll is unsuccessful.
 */
internal class BackgroundPollRun(
    private val optedIn: suspend () -> Boolean,
    private val reschedule: () -> Unit,
    private val poll: suspend () -> Unit,
    private val onFailure: (Throwable) -> Unit,
) {
    suspend fun run(): Boolean = try {
        if (optedIn()) {
            reschedule()
            poll()
        }
        true
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        onFailure(e)
        false
    }

    fun launchIn(scope: CoroutineScope, complete: (success: Boolean) -> Unit): Job {
        var succeeded = false
        val job = scope.launch { succeeded = run() }
        job.invokeOnCompletion { cause -> complete(cause == null && succeeded) }
        return job
    }
}
