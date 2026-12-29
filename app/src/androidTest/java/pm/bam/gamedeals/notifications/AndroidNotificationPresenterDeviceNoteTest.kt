package pm.bam.gamedeals.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.repositories.notifications.AlertKind
import pm.bam.gamedeals.domain.repositories.notifications.DeviceNote
import pm.bam.gamedeals.domain.repositories.notifications.PendingNotificationAlert
import pm.bam.gamedeals.logging.analytics.NoOpAnalytics

/**
 * Steam Deck and Linux: an alert line for a game Valve rated Unsupported on the user's devices ends in "· not for Deck",
 * as the OS shows it. Only the noted game's line gets it, and the alert still posts (device test pass, 17 Dec 2026).
 */
@RunWith(AndroidJUnit4::class)
class AndroidNotificationPresenterDeviceNoteTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val ids = listOf(WAITLIST_SUMMARY_ID, BUNDLE_WATCH_BUNDLES_ID)

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        ids.forEach(manager::cancel)
        // The system clears them a moment later; without waiting, a test could read the previous test's notification.
        repeat(50) {
            if (manager.activeNotifications.none { it.id in ids }) return
            Thread.sleep(100)
        }
    }

    @After
    fun tearDown() = ids.forEach(manager::cancel)

    // Games without a current deal keep the line short and price-free: "Elden Ring · deal expired".
    private fun waitlistAlert(vararg titles: Pair<String, String>, note: DeviceNote?) = PendingNotificationAlert(
        notificationId = "n1",
        title = "Waitlist",
        games = titles.map { (id, title) -> NotificationDealGame(gameId = id, title = title) },
        kind = AlertKind.WAITLIST,
        deviceNote = note,
    )

    @Test
    fun only_the_noted_game_says_it_is_not_for_the_deck() = runBlocking {
        AndroidNotificationPresenter(context, NoOpAnalytics).present(
            listOf(waitlistAlert("g1" to "Destiny 2", "g2" to "Hades", note = DeviceNote(setOf("g1"), listOf(PlayDevice.SteamDeck)))),
        )

        assertEquals(
            listOf("Destiny 2 · deal expired · not for Deck", "Hades · deal expired"),
            waitFor(WAITLIST_SUMMARY_ID).extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() },
        )
    }

    @Test
    fun with_two_devices_the_note_says_your_devices() = runBlocking {
        AndroidNotificationPresenter(context, NoOpAnalytics).present(
            listOf(
                waitlistAlert(
                    "g1" to "Destiny 2",
                    note = DeviceNote(setOf("g1"), listOf(PlayDevice.SteamDeck, PlayDevice.SteamOs)),
                ),
            ),
        )

        assertEquals(
            "Destiny 2 · deal expired · not for your devices",
            waitFor(WAITLIST_SUMMARY_ID).extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun a_bundle_alert_names_the_one_device() = runBlocking {
        AndroidNotificationPresenter(context, NoOpAnalytics).present(
            listOf(
                PendingNotificationAlert(
                    notificationId = "b1",
                    title = "Destiny 2 is in Humble Choice, from \$11.99",
                    games = emptyList(),
                    gameId = "g1",
                    kind = AlertKind.WAITLIST_BUNDLE,
                    deviceNote = DeviceNote(setOf("g1"), listOf(PlayDevice.LinuxPc, PlayDevice.SteamOs)),
                ),
            ),
        )

        assertEquals(
            "Destiny 2 is in Humble Choice, from \$11.99 · not for SteamOS / Linux",
            waitFor(BUNDLE_WATCH_BUNDLES_ID).extras.getCharSequence(Notification.EXTRA_TEXT).toString(),
        )
    }

    @Test
    fun without_a_note_the_line_is_unchanged() = runBlocking {
        AndroidNotificationPresenter(context, NoOpAnalytics).present(listOf(waitlistAlert("g2" to "Hades", note = null)))

        assertEquals("Hades · deal expired", waitFor(WAITLIST_SUMMARY_ID).extras.getCharSequence(Notification.EXTRA_TEXT).toString())
    }

    private fun waitFor(id: Int): Notification {
        repeat(50) {
            manager.activeNotifications.firstOrNull { it.id == id }?.let { return it.notification }
            Thread.sleep(100)
        }
        error("Notification $id was not posted")
    }
}
