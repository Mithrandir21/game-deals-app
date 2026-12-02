package pm.bam.gamedeals.integration

import android.content.Intent
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.domain.repositories.account.AccountRepository
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.integration.support.FakeItadServer

/**
 * Opening the app with no connection after using it online: it opens on its tabs, not an error or a crash, and the
 * waitlist still shows each game at the price last seen, even after the reopened screen's refresh fails to price it. Every ITAD call fails as a dropped connection would, not
 * with an HTTP error. A test can't restart the app's process, so this reopens the app's screen offline rather than
 * cold-starting it; what the app keeps on disk is covered by the database and settings tests.
 */
class OfflineStartJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val koin get() = GlobalContext.get()

    @Before
    fun setUp() {
        FakeItadServer.reset()
        FakeItadServer.shops()
        FakeItadServer.signedInAccount(username = "journey-user", waitlist = mapOf(HADES to "Hades"))
        FakeItadServer.bestPrice(HADES, shop = "Steam", price = 4.99, regular = 24.99, cut = 80)
        runBlocking {
            koin.get<SettingsRepository>().setOnboardingCompleted(true)
            koin.get<AccountRepository>().login()
        }
    }

    @After
    fun tearDown() {
        scenario?.close()
        FakeItadServer.offline = false
        runBlocking { koin.get<AccountRepository>().logout() }
        FakeItadServer.reset()
    }

    @Test
    fun reopening_offline_shows_the_tabs_and_the_waitlist_at_its_last_price() {
        launch()
        openWaitlist()
        compose.waitFor(hasText("$4.99", substring = true))
        scenario?.close()

        FakeItadServer.offline = true
        launch()

        compose.waitFor(hasText("Account"))
        openWaitlist()
        // The list was still in its short reuse window, so the reopened screen rebuilt it with every price request
        // failing. Only once that rebuild is in does the screen show what the app kept rather than what it had drawn.
        compose.waitUntil(timeoutMillis = 60_000) {
            runBlocking { koin.get<WaitlistRepository>().observeWaitlistDisplay().first()?.priceFetchIncomplete == true }
        }
        compose.waitFor(hasText("Hades"))
        compose.waitFor(hasText("$4.99", substring = true))
    }

    private fun openWaitlist() {
        compose.click(hasText("Account"))
        compose.click(hasText("Waitlisted"))
    }

    private fun launch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        scenario = ActivityScenario.launch(
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
        )
    }

    private companion object {
        const val HADES = "018d937f-33f0-7200-80fc-87f769196c84"
    }
}
