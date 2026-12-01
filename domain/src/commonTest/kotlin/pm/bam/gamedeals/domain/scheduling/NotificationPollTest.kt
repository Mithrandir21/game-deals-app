package pm.bam.gamedeals.domain.scheduling

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.repositories.bundlewatch.BundleWatchChecker
import pm.bam.gamedeals.domain.repositories.franchise.FollowedFranchiseChecker
import pm.bam.gamedeals.domain.repositories.notifications.AlertKind
import pm.bam.gamedeals.domain.repositories.notifications.CollectedAlerts
import pm.bam.gamedeals.domain.repositories.notifications.NotificationPresenter
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSync
import pm.bam.gamedeals.domain.repositories.notifications.PendingNotificationAlert
import pm.bam.gamedeals.domain.repositories.notifications.PresentedAlerts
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
    private val presenter: NotificationPresenter = mock(MockMode.autoUnit) {
        everySuspend { present(any()) } calls { (alerts: List<PendingNotificationAlert>) -> PresentedAlerts(posted = alerts.map { it.kind }.toSet()) }
    }
    private val reminder: WinterSaleReminder = mock(MockMode.autoUnit)
    private val bundleWatch: BundleWatchChecker = mock(MockMode.autoUnit) {
        everySuspend { collectNewAlerts() } returns CollectedAlerts(emptyList())
    }

    private val flags = FakeFeatureFlags()

    private fun alert(id: String) = PendingNotificationAlert(id, "title-$id", emptyList())

    @Test
    fun the_switches_are_refreshed_before_anything_is_checked() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(emptyList())
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList())

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        assertEquals(1, flags.refreshCount)
    }

    @Test
    fun bundle_watch_switched_off_is_skipped_and_the_rest_still_runs() = runTest {
        val itad = listOf(alert("n1"))
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(itad)
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList())
        everySuspend { bundleWatch.collectNewAlerts() } returns CollectedAlerts(listOf(alert("b1")))
        flags.set(FeatureFlag.BundleWatch, false)

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(0)) { bundleWatch.collectNewAlerts() }
        verifySuspend(exactly(1)) { presenter.present(itad) }
    }

    @Test
    fun new_alerts_from_both_arms_are_unioned_and_handed_to_the_presenter() = runTest {
        val itad = listOf(alert("n1"), alert("n2"))
        val franchise = listOf(alert("f1"))
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(itad)
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(franchise)

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad + franchise) }
        verifySuspend(exactly(1)) { reminder.onSummaryPosted() }
    }

    @Test
    fun no_new_alerts_from_either_arm_does_not_touch_the_presenter() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(emptyList())
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList())

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(0)) { presenter.present(any()) }
        verifySuspend(exactly(1)) { reminder.sync() }
        verifySuspend(exactly(0)) { reminder.onSummaryPosted() }
    }

    @Test
    fun a_sync_failure_propagates_so_the_worker_can_retry() = runTest {
        everySuspend { sync.syncAndCollectNew() } throws RuntimeException("boom")
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList())

        assertFailsWith<RuntimeException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(0)) { presenter.present(any()) }
        verifySuspend(exactly(1)) { reminder.sync() }
    }

    @Test
    fun a_sync_failure_still_delivers_the_franchise_and_bundle_alerts_before_it_propagates() = runTest {
        val franchise = listOf(alert("f1"))
        val bundles = listOf(alert("b1"))
        everySuspend { sync.syncAndCollectNew() } throws RuntimeException("itad down")
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(franchise)
        everySuspend { bundleWatch.collectNewAlerts() } returns CollectedAlerts(bundles)

        assertFailsWith<RuntimeException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(1)) { presenter.present(franchise + bundles) }
        verifySuspend(exactly(1)) { reminder.onSummaryPosted() }
    }

    @Test
    fun a_cancelled_franchise_check_stops_the_poll() = runTest {
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(listOf(alert("n1")))
        everySuspend { checker.collectCrossedAlerts() } throws CancellationException("stopped")

        assertFailsWith<CancellationException> { runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags) }

        verifySuspend(exactly(0)) { bundleWatch.collectNewAlerts() }
        verifySuspend(exactly(0)) { presenter.present(any()) }
    }

    @Test
    fun a_franchise_check_failure_is_best_effort_and_still_presents_the_sync_alerts() = runTest {
        val itad = listOf(alert("n1"))
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(itad)
        everySuspend { checker.collectCrossedAlerts() } throws RuntimeException("igdb down")

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad) }
    }

    @Test
    fun bundle_watch_alerts_join_the_others() = runTest {
        val itad = listOf(alert("n1"))
        val bundles = listOf(alert("b1"))
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(itad)
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList())
        everySuspend { bundleWatch.collectNewAlerts() } returns CollectedAlerts(bundles)

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        verifySuspend(exactly(1)) { presenter.present(itad + bundles) }
    }

    @Test
    fun alerts_the_phone_did_not_post_are_not_recorded_so_the_next_poll_brings_them_back() = runTest {
        val recorded = mutableListOf<List<PendingNotificationAlert>>()
        val waitlist = alert("n1")
        val series = PendingNotificationAlert("f1", "title-f1", emptyList(), gameId = "g1")
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts(listOf(waitlist)) { recorded += it }
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(listOf(series)) { recorded += it }
        // The waitlist summary posted; the followed-series one was refused.
        everySuspend { presenter.present(any()) } returns PresentedAlerts(posted = setOf(AlertKind.WAITLIST))

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        assertEquals(listOf(emptyList(), listOf(waitlist)), recorded) // the series check records nothing as delivered
    }

    @Test
    fun with_nothing_to_post_every_source_still_records_what_it_saw() = runTest {
        var recordedBaseline = false
        everySuspend { sync.syncAndCollectNew() } returns CollectedAlerts.None
        everySuspend { checker.collectCrossedAlerts() } returns CollectedAlerts(emptyList()) { recordedBaseline = true }

        runNotificationPoll(sync, checker, presenter, reminder, bundleWatch, flags)

        assertTrue(recordedBaseline)
        verifySuspend(exactly(0)) { presenter.present(any()) }
    }
}
