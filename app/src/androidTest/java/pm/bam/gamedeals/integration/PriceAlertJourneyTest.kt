package pm.bam.gamedeals.integration

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.http.HttpMethod
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.domain.repositories.account.AccountRepository
import pm.bam.gamedeals.domain.repositories.notifications.NotificationSettings
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.domain.scheduling.NotificationScheduler
import pm.bam.gamedeals.integration.support.FakeItadServer
import pm.bam.gamedeals.integration.support.FakeItadServer.now
import pm.bam.gamedeals.integration.support.FakeItadServer.usd

/**
 * A price drop from alert to game, through the real app: with alerts on, signing in arms the background check (the
 * app's own startup work), WorkManager runs the production poll against [FakeItadServer], the phone shows the alert
 * with the game's new price, and tapping it opens the notification in the app with the same game at the same price.
 */
class PriceAlertJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val koin get() = GlobalContext.get()
    private val context: Context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val notifications get() = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        notifications.cancelAll()
        FakeItadServer.reset()
        FakeItadServer.signedInAccount(username = "journey-user", waitlist = mapOf(HADES to "Hades"))
        FakeItadServer.bestPrice(HADES, shop = "Steam", price = 4.99, regular = 24.99, cut = 80)
        FakeItadServer.reply(HttpMethod.Get, "/notifications/v1", """[{"id":"n1","type":"waitlist","title":"Price drop","timestamp":"${now()}","read":null}]""")
        FakeItadServer.reply(
            HttpMethod.Get, "/notifications/waitlist/v1",
            """{"id":"n1","timestamp":"${now()}","read":null,"games":[{"id":"$HADES","slug":"hades","title":"Hades","type":"game",
                |"mature":false,"historyLow":${usd(4.99)},"lastPrice":${usd(9.99)},"deals":[{"shop":{"id":61,"name":"Steam"},
                |"price":${usd(4.99)},"regular":${usd(24.99)},"cut":80,"voucher":null,"storeLow":${usd(4.99)},"flag":"H","drm":[],
                |"platforms":[],"timestamp":"${now()}","expiry":null,"url":"https://itad.link/hades"}]}]}""".trimMargin(),
        )
        runBlocking {
            koin.get<SettingsRepository>().setOnboardingCompleted(true)
            koin.get<NotificationSettings>().setEnabled(true)
        }
    }

    @After
    fun tearDown() {
        scenario?.close()
        runBlocking {
            koin.get<AccountRepository>().logout()
            koin.get<NotificationSettings>().setEnabled(false)
            koin.get<NotificationScheduler>().cancel()
        }
        notifications.cancelAll()
        FakeItadServer.reset()
    }

    @Test
    fun a_price_drop_alerts_with_the_new_price_and_the_tap_opens_that_game_at_that_price() {
        launch()
        // Sign-in with alerts on is what arms the background check; nothing else here starts it.
        runBlocking { koin.get<AccountRepository>().login() }

        val alert = waitForAlert(timeoutMillis = 60_000)
        val text = alert.allText()
        assertTrue("the alert names the game and its new price: $text", "Hades" in text && "$4.99" in text && "-80%" in text)

        alert.contentIntent.send()
        compose.click(hasText("Hades", substring = true))
        compose.waitFor(hasText("$4.99", substring = true))
    }

    private fun launch() {
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** The waitlist alert in the phone's notification shade, once the background check has posted it. */
    private fun waitForAlert(timeoutMillis: Long): Notification {
        var alert: Notification? = null
        compose.waitUntil(timeoutMillis) {
            alert = notifications.activeNotifications.map { it.notification }.firstOrNull { "Hades" in it.allText() }
            alert != null
        }
        return alert!!
    }

    private fun Notification.allText(): String = buildList {
        add(extras.getCharSequence(Notification.EXTRA_TITLE))
        add(extras.getCharSequence(Notification.EXTRA_TEXT))
        extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.let(::addAll)
    }.filterNotNull().joinToString(" | ")

    private companion object {
        const val HADES = "018d937f-33f0-7200-80fc-87f769196c84"
    }
}
