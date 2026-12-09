package pm.bam.gamedeals.integration

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import io.ktor.http.HttpMethod
import io.ktor.http.content.TextContent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.domain.models.DEFAULT_COUNTRY
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.integration.support.FakeItadServer

/**
 * A new user's first launch: the onboarding carousel, choosing the United Kingdom as the price region, skipping alerts
 * and sign-in, then Home asking ITAD for UK deals and showing them in pounds. Region is what makes a price right or
 * wrong for a user, so the journey checks it end to end rather than screen by screen.
 */
class FirstLaunchJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null
    private val koin get() = GlobalContext.get()

    @Before
    fun setUp() {
        FakeItadServer.reset()
        FakeItadServer.shops()
        // ITAD prices a deal in the requested region's currency: pounds for the UK, dollars otherwise.
        FakeItadServer.reply(HttpMethod.Post, "/deals/v2") { request ->
            val gb = "\"country\":\"GB\"" in (request.body as TextContent).text
            val (amount, currency) = if (gb) 3.99 to "GBP" else 4.99 to "USD"
            """{"nextOffset":1,"hasMore":false,"list":[{"id":"$HADES","slug":"hades","title":"Hades","assets":{},"deal":{"shop":{"id":61,"name":"Steam"},
                |"price":{"amount":$amount,"amountInt":${Math.round(amount * 100)},"currency":"$currency"},
                |"regular":{"amount":19.99,"amountInt":1999,"currency":"$currency"},"cut":80,"url":"https://itad.link/hades"}}]}""".trimMargin()
        }
        runBlocking {
            koin.get<SettingsRepository>().setOnboardingCompleted(false)
            koin.get<RegionRepository>().setSelectedCountry(DEFAULT_COUNTRY)
        }
    }

    @After
    fun tearDown() {
        scenario?.close()
        runBlocking {
            koin.get<SettingsRepository>().setOnboardingCompleted(true)
            koin.get<RegionRepository>().setSelectedCountry(DEFAULT_COUNTRY)
        }
        FakeItadServer.reset()
    }

    @Test
    fun onboarding_with_the_uk_chosen_lands_on_home_with_uk_deals_in_pounds() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        scenario = ActivityScenario.launch(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

        compose.waitFor(hasText("Never miss a deal"))
        repeat(PAGES_BEFORE_REGION) { compose.click(hasText("Next")) }

        compose.waitFor(hasText("Prices for your region"))
        compose.click(hasText("Change region"))
        compose.waitFor(hasText("Choose your price region"))
        // The country list (its rows are the radio buttons), not the onboarding pages behind the sheet. On a short
        // phone the list node can be replaced mid-scroll (found in Test Lab on a 360x640 dp phone): find it again and
        // retry. By its rows' role, not a country's name, as a part-way scroll takes the first countries off screen.
        compose.waitUntil(timeoutMillis = 15_000) {
            runCatching {
                compose.onAllNodes(hasScrollToNodeAction() and hasAnyDescendant(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)))
                    .onFirst()
                    .performScrollToNode(hasText("United Kingdom"))
            }.isSuccess
        }
        compose.onAllNodes(hasText("United Kingdom")).onFirst().performClick()

        compose.click(hasText("Next"))
        compose.click(hasText("Not now"))
        compose.click(hasText("Next"))
        compose.click(hasText("Maybe later"))

        compose.waitFor(hasText("£3.99", substring = true))
        val countries = FakeItadServer.requests.filter { it.url.encodedPath == "/deals/v2" }.map { (it.body as TextContent).text }
        assertTrue("Home asked for UK deals: $countries", countries.isNotEmpty() && countries.all { "\"country\":\"GB\"" in it })
    }

    private companion object {
        const val HADES = "018d937f-33f0-7200-80fc-87f769196c84"

        /** Welcome, the tabs, Deals, saving games: the pages before the region step. */
        const val PAGES_BEFORE_REGION = 4
    }
}
