package pm.bam.gamedeals.domain.scheduling

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.repositories.bundlewatch.BundleWatchChecker
import pm.bam.gamedeals.domain.repositories.franchise.FollowedFranchiseChecker
import pm.bam.gamedeals.domain.repositories.notifications.NotificationPresenter
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSync
import pm.bam.gamedeals.domain.repositories.notifications.PendingNotificationAlert
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.testing.FakeFeatureFlags
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The shared poll body driven by the Android worker / iOS BGTask handler. */
class NotificationPollTest {

    private val sync: NotificationSync = mock(MockMode.autoUnit)
    private val checker: FollowedFranchiseChecker = mock(MockMode.autoUnit)
    private val presenter: NotificationPresenter = mock(MockMode.autoUnit)
    private val reminder: WinterSaleReminder = mock(MockMode.autoUnit)
    private val bundleWatch: BundleWatchChecker = mock(MockMode.autoUnit) {
        everySuspend { collectNewAlerts() } returns emptyList()
    }

    private val flags = FakeFeatureFlags()

    private fun alert(id: String) = PendingNotificationAlert(id, "title-$id", emptyList())

    @Test
    fun the_switches_are_refreshed_before_anything_is_checked() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns emptyList()
        everySuspend { checker.collectCrossedAlerts() } returns emptyList()

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        assertEquals(1, flags.refreshCount)
    }

    @Test
    fun bundle_watch_switched_off_is_skipped_and_the_rest_still_runs() = runTest {
        val itad = listOf(alert("n1"))
        everySuspend { sync.syncAndCollectNew() } returns itad
        everySuspend { checker.collectCrossedAlerts() } returns emptyList()
        everySuspend { bundleWatch.collectNewAlerts() } returns listOf(alert("b1"))
        flags.set(FeatureFlag.BundleWatch, false)

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(0)) { bundleWatch.collectNewAlerts() }
        verifySuspend(exactly(1)) { presenter.present(itad) }
    }

    @Test
    fun new_alerts_from_both_arms_are_unioned_and_handed_to_the_presenter() = runTest {
        val itad = listOf(alert("n1"), alert("n2"))
        val franchise = listOf(alert("f1"))
        everySuspend { sync.syncAndCollectNew() } returns itad
        everySuspend { checker.collectCrossedAlerts() } returns franchise

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad + franchise) }
        verifySuspend(exactly(1)) { reminder.onSummaryPosted() }
    }

    @Test
    fun no_new_alerts_from_either_arm_does_not_touch_the_presenter() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns emptyList()
        everySuspend { checker.collectCrossedAlerts() } returns emptyList()

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(0)) { presenter.present(any()) }
        verifySuspend(exactly(1)) { reminder.sync() }
        verifySuspend(exactly(0)) { reminder.onSummaryPosted() }
    }

    @Test
    fun a_sync_failure_propagates_so_the_worker_can_retry() = runTest {
        everySuspend { sync.syncAndCollectNew() } throws RuntimeException("boom")
        everySuspend { checker.collectCrossedAlerts() } returns emptyList()

        assertFailsWith<RuntimeException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(0)) { presenter.present(any()) }
        verifySuspend(exactly(1)) { reminder.sync() }
    }

    @Test
    fun a_sync_failure_still_delivers_the_franchise_and_bundle_alerts_before_it_propagates() = runTest {
        val franchise = listOf(alert("f1"))
        val bundles = listOf(alert("b1"))
        everySuspend { sync.syncAndCollectNew() } throws RuntimeException("itad down")
        everySuspend { checker.collectCrossedAlerts() } returns franchise
        everySuspend { bundleWatch.collectNewAlerts() } returns bundles

        assertFailsWith<RuntimeException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(1)) { presenter.present(franchise + bundles) }
        verifySuspend(exactly(1)) { reminder.onSummaryPosted() }
    }

    @Test
    fun a_cancelled_franchise_check_stops_the_poll() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns listOf(alert("n1"))
        everySuspend { checker.collectCrossedAlerts() } throws CancellationException("stopped")

        assertFailsWith<CancellationException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(0)) { bundleWatch.collectNewAlerts() }
        verifySuspend(exactly(0)) { presenter.present(any()) }
    }

    @Test
    fun a_franchise_check_failure_is_best_effort_and_still_presents_the_sync_alerts() = runTest {
        val itad = listOf(alert("n1"))
        everySuspend { sync.syncAndCollectNew() } returns itad
        everySuspend { checker.collectCrossedAlerts() } throws RuntimeException("igdb down")

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad) }
    }

    @Test
    fun bundle_watch_alerts_join_the_others() = runTest {
        val itad = listOf(alert("n1"))
        val bundles = listOf(alert("b1"))
        everySuspend { sync.syncAndCollectNew() } returns itad
        everySuspend { checker.collectCrossedAlerts() } returns emptyList()
        everySuspend { bundleWatch.collectNewAlerts() } returns bundles

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad + bundles) }
    }
}
