package pm.bam.gamedeals.domain.scheduling

import kotlinx.coroutines.CancellationException
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository
import pm.bam.gamedeals.domain.repositories.notifications.annotateDeviceNotes
import pm.bam.gamedeals.domain.repositories.bundlewatch.BundleWatchChecker
import pm.bam.gamedeals.domain.repositories.franchise.FollowedFranchiseChecker
import pm.bam.gamedeals.domain.repositories.notifications.AlertKind
import pm.bam.gamedeals.domain.repositories.notifications.NotificationPresenter
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSync
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags

/**
 * The shared body of one background notification poll: drive the ITAD [NotificationSync], the
 * client-side [FollowedFranchiseChecker] (followed-franchise deal alerts) and [BundleWatchChecker] (waitlisted games
 * in bundles and giveaways), then hand any genuinely-new
 * alerts to the platform [NotificationPresenter]. Extracted from the Android [NotificationPollWorker] so the
 * present-only-when-there's-something guard is unit-testable (and reusable by the iOS BGTask handler).
 *
 * An ITAD-sync failure propagates so the caller (the worker) can map it to a WorkManager retry, but only after the
 * other alerts are handed over; the franchise check is best-effort and never fails the poll (a still-delivered ITAD sync shouldn't be lost
 * because IGDB/ITAD pricing hiccuped). The Winter Sale reminder is aligned first and told about a posted summary;
 * it never throws, so it can't fail the poll either. The remote switches are refreshed first, so the bundle check
 * follows its [FeatureFlag.BundleWatch] switch.
 */
internal suspend fun runNotificationPoll(
    sync: NotificationSync,
    checker: FollowedFranchiseChecker,
    presenter: NotificationPresenter,
    reminder: WinterSaleReminder,
    bundleWatch: BundleWatchChecker,
    featureFlags: FeatureFlags,
    devices: DeviceRatingsRepository? = null,
) {
    // The poll is also how switches reach a phone whose app isn't opened; never throws.
    featureFlags.awaitRefresh()
    reminder.sync()
    // A failed ITAD sync must not hold back the followed-franchise and bundle alerts, which don't need the account.
    // It is rethrown once those are out, so the worker still retries; their own "seen" records stop a repeat then.
    val syncAlerts = catchingFailure { sync.syncAndCollectNew() }
    val franchiseAlerts = catchingFailure { checker.collectCrossedAlerts() }.getOrNull()
    // Never throws; signed out it is empty. Switched off, it is skipped, so it carries on from what it had seen.
    val bundleAlerts = if (featureFlags.isEnabled(FeatureFlag.BundleWatch)) bundleWatch.collectNewAlerts() else null
    val batches = listOfNotNull(syncAlerts.getOrNull(), franchiseAlerts, bundleAlerts)
    val alerts = batches.flatMap { it.alerts }
    // Each source records what it saw only after the phone has taken its alerts: one that failed to post comes back next
    // poll. With nothing to post, every source still records its baseline and pruning.
    val handled = if (alerts.isEmpty()) {
        AlertKind.entries.toSet()
    } else {
        val presented = presenter.present(annotateDeviceNotes(alerts, devices))
        if (presented.posted.isNotEmpty()) reminder.onSummaryPosted()
        presented.handled
    }
    franchiseAlerts?.let { batch -> catchingFailure { batch.acknowledge(handled) } }
    bundleAlerts?.let { batch -> catchingFailure { batch.acknowledge(handled) } }
    // The ITAD sync's record is the one that must not be lost silently, so its failure fails the poll (and retries it).
    syncAlerts.getOrNull()?.acknowledge(handled)
    syncAlerts.getOrThrow()
}

/** Like `runCatching`, but a cancelled poll stops here instead of carrying on as if a check had merely failed. */
private suspend fun <T> catchingFailure(block: suspend () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        Result.failure(e)
    }
