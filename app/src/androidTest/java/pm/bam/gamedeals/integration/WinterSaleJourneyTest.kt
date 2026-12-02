package pm.bam.gamedeals.integration

import android.Manifest
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.integration.support.TestWinterSale
import pm.bam.gamedeals.notifications.EXTRA_NOTIFICATION_ROUTE

/**
 * The sale through the real app: Home's card, the hub, a store's full list and back, "For you", and the reminder
 * notification's link. Only the sale's sources are faked ([TestWinterSale] turned on, and ITAD's counts and deals);
 * the repositories, view models, navigation routes and screens are the production ones.
 */
class WinterSaleJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        TestWinterSale.onSale = true
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        if (Build.VERSION.SDK_INT >= 33) {
            instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        runBlocking { GlobalContext.get().get<SettingsRepository>().setOnboardingCompleted(true) }
    }

    @After
    fun tearDown() {
        scenario?.close()
        TestWinterSale.onSale = false
    }

    @Test
    fun the_home_card_opens_the_hub_then_a_store_list_and_back() {
        launch()

        compose.waitFor(hasText("40,000+ deals across 8 stores"))
        compose.onNodeWithText("40,000+ deals across 8 stores").performClick()

        compose.waitFor(hasText("For you"))
        compose.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasContentDescription(STEAM_TILE))
        compose.onNodeWithContentDescription(STEAM_TILE).performClick()

        compose.waitFor(hasText("33,646 deals · top games, most popular first"))
        compose.waitFor(hasText("Steam game 1"))

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitFor(hasText("For you"))
    }

    @Test
    fun the_reminder_notification_opens_the_hub_and_for_you_opens_the_personal_guide() {
        launch(route = "winter_sale_guide")

        compose.waitFor(hasText("For you"))
        compose.onNodeWithText("For you").performClick()

        // Signed out in tests, so the personal guide asks to sign in for the waitlist.
        compose.waitFor(hasText("Connect IsThereAnyDeal to see your waitlist"))
    }

    private fun launch(route: String? = null) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(context, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (route != null) putExtra(EXTRA_NOTIFICATION_ROUTE, route)
        }
        scenario = ActivityScenario.launch(intent)
    }

    private fun ComposeTestRule.waitFor(matcher: SemanticsMatcher) {
        waitUntil(timeoutMillis = 15_000) { onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty() }
    }

    companion object {
        private const val STEAM_TILE = "Steam, 33,646 deals. See all"
    }
}
