package pm.bam.gamedeals.integration

import android.content.Intent
import android.content.SharedPreferences
import pm.bam.gamedeals.common.di.SECURE_QUALIFIER
import pm.bam.gamedeals.common.di.SETTINGS_QUALIFIER
import pm.bam.gamedeals.domain.db.DomainDatabase
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.integration.support.FakeItadBrowser
import pm.bam.gamedeals.integration.support.FakeItadServer
import pm.bam.gamedeals.widget.WaitlistDealsState
import pm.bam.gamedeals.widget.WaitlistDealsWidget

/**
 * Signing in and out through the real app: the Account tab's button runs the production OAuth flow (PKCE and state
 * check, token exchange, username fetch) against [FakeItadServer], the app's own startup work syncs the waitlist, the
 * list and the home-screen widget show it, and signing out leaves nothing of the account behind.
 */
class SignInJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val koin get() = GlobalContext.get()

    @Before
    fun setUp() {
        FakeItadServer.reset()
        FakeItadServer.signedInAccount(username = "journey-user", waitlist = mapOf(HADES to "Hades"))
        FakeItadServer.bestPrice(HADES, shop = "Steam", price = 4.99, regular = 24.99, cut = 80)
        runBlocking { koin.get<SettingsRepository>().setOnboardingCompleted(true) }
    }

    @After
    fun tearDown() {
        scenario?.close()
        runBlocking { koin.get<AuthTokenStore>().clear() }
        FakeItadServer.reset()
    }

    @Test
    fun signing_in_syncs_the_waitlist_to_the_list_and_widget_and_signing_out_wipes_it() {
        launch()

        compose.click(hasText("Account"))
        compose.click(hasText("Connect your IsThereAnyDeal account"))
        compose.waitFor(hasText("Disconnect"))

        // The sign-in itself: an authorization code exchanged with the PKCE verifier, never a bare code.
        val tokenRequest = FakeItadServer.formSentTo("/oauth/token/")
        assertEquals(FakeItadBrowser.CODE, tokenRequest["code"])
        assertEquals("authorization_code", tokenRequest["grant_type"])
        assertTrue("the PKCE verifier must be sent", tokenRequest["code_verifier"].orEmpty().length >= 43)

        compose.click(hasText("Waitlisted"))
        compose.waitFor(hasText("Hades"))

        val widget = waitForWidget { it is WaitlistDealsState.Loaded && it.deals.isNotEmpty() } as WaitlistDealsState.Loaded
        assertEquals(listOf("Hades" to "$4.99"), widget.deals.map { it.title to it.price })

        Espresso.pressBack()
        compose.click(hasText("Disconnect"))
        compose.waitFor(hasText("Connect your IsThereAnyDeal account"))

        runBlocking {
            assertNull(koin.get<AuthTokenStore>().getAccessToken())
            assertEquals(emptySet<String>(), koin.get<WaitlistRepository>().observeWaitlistIds().first())
        }
        assertEquals(WaitlistDealsState.SignedOut, waitForWidget { it == WaitlistDealsState.SignedOut })
        assertNothingOfTheAccountIsStored()
    }

    /**
     * What sign-out must leave on the phone: no token in the secure store, none of the account's lists in the settings
     * file (which backups carry), and no rows in the library tables. The screens hide a signed-out account's data on
     * their own, so this looks at the stores themselves. The library is wiped in the background, so it is waited for.
     */
    private fun assertNothingOfTheAccountIsStored() {
        val secure = koin.get<SharedPreferences>(SECURE_QUALIFIER)
        val settings = koin.get<SharedPreferences>(SETTINGS_QUALIFIER)
        val database = koin.get<DomainDatabase>().openHelper.readableDatabase
        fun libraryRows() = LIBRARY_TABLES.sumOf { table ->
            database.query("SELECT COUNT(*) FROM $table").use { it.moveToFirst(); it.getInt(0) }
        }
        compose.waitUntil(timeoutMillis = 15_000) {
            libraryRows() == 0 && ACCOUNT_SNAPSHOT_KEYS.none(settings::contains)
        }
        assertEquals(emptySet<String>(), secure.all.keys.filter { it.startsWith("itad") }.toSet())
    }

    private fun launch() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** What the waitlist widget would draw now, retried until [done] (the sync and pricing run in the background). */
    private fun waitForWidget(done: (WaitlistDealsState) -> Boolean): WaitlistDealsState {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        var state: WaitlistDealsState? = null
        compose.waitUntil(timeoutMillis = 15_000) {
            state = runBlocking { WaitlistDealsWidget().load(context) }
            done(state!!)
        }
        return state!!
    }

    private companion object {
        const val HADES = "018d937f-33f0-7200-80fc-87f769196c84"
        val LIBRARY_TABLES = listOf("WaitlistGameId", "CollectionGameId", "IgnoredGameId")
        val ACCOUNT_SNAPSHOT_KEYS = listOf("waitlist_display_snapshot", "collection_display_snapshot", "notification_cache")
    }
}

internal fun ComposeTestRule.waitFor(matcher: SemanticsMatcher, timeoutMillis: Long = 15_000) {
    waitUntil(timeoutMillis) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
}

internal fun ComposeTestRule.click(matcher: SemanticsMatcher) {
    waitFor(matcher)
    val node = onAllNodes(matcher).onFirst()
    // Only nodes inside a scrolling list can be scrolled to; tabs and buttons on screen are clicked as they are.
    runCatching { node.performScrollTo() }
    node.performClick()
}
