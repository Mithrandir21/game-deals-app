package pm.bam.gamedeals.integration

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.core.context.GlobalContext
import pm.bam.gamedeals.MainActivity
import pm.bam.gamedeals.common.links.ShareLinks
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.integration.support.FakeItadServer

/**
 * Links into the app. A game or wishlist link from gamedeals.bam.pm opens that game's page or the shared list, through
 * the real link handling and screens against [FakeItadServer]. The main screen is open to every app on the phone, so
 * it can be sent any link at all: anything that isn't exactly one of ours must open the app as normal and never
 * reach a server.
 */
class SharedLinkJourneyTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        FakeItadServer.reset()
        FakeItadServer.gameInfo(mapOf(HADES to "Hades", CELESTE to "Celeste"))
        runBlocking { GlobalContext.get().get<SettingsRepository>().setOnboardingCompleted(true) }
    }

    @After
    fun tearDown() {
        scenario?.close()
        FakeItadServer.reset()
    }

    @Test
    fun a_game_link_opens_that_games_page() {
        // No shop list: a fresh install whose first shop fetch failed still shows the price, under the shop's own name.
        FakeItadServer.bestPrice(HADES, shop = "Steam", price = 4.99, regular = 24.99, cut = 80)
        open(ShareLinks.game(HADES)!!)

        compose.waitFor(hasText("Hades"))
        // On a narrow phone with larger text (320 dp at 115%, found in Test Lab) the store row stacks, and its price is
        // then only in what a screen reader says ("Steam, save 80%, $4.99"), as it already is on the price card.
        compose.waitFor(hasText("$4.99", substring = true) or hasContentDescription("$4.99", substring = true))
    }

    @Test
    fun a_wishlist_link_opens_the_shared_list_with_its_games() {
        open(ShareLinks.wishlist(listOf(HADES, CELESTE))!!)

        compose.waitFor(hasText("Hades"))
        compose.waitFor(hasText("Celeste"))
    }

    @Test
    fun links_that_are_not_exactly_ours_open_the_app_as_normal_and_reach_no_server() {
        val elevenGames = List(11) { "018d937f-33f0-7200-80fc-87f7691968${10 + it}" }
        val hostile = listOf(
            "https://gamedeals.bam.pm/g/not-a-game-id",
            "http://gamedeals.bam.pm/g/$HADES",
            "https://evil.example/g/$HADES",
            "https://gamedeals.bam.pm.evil.example/g/$HADES",
            "https://gamedeals.bam.pm/g/$HADES%2F..%2F..%2Fadmin",
            "https://gamedeals.bam.pm/w/" + "A".repeat(22 * 11),
            "https://gamedeals.bam.pm/x/$HADES",
            "javascript:alert(1)",
            "file:///data/data/pm.bam.gamedeals/shared_prefs/gamedeals_secure_storage.xml",
        )
        // A list longer than the app allows can't even be built as a link.
        assertEquals(null, ShareLinks.wishlist(elevenGames))

        hostile.forEach { link ->
            open(link)
            // The tabs only show on the app's top-level screens, never on a game page or a shared list.
            compose.waitFor(hasText("Account"))
            scenario?.close()
        }

        val gameRequests = FakeItadServer.requests.map { it.url.toString() }.filter { "/games/" in it }
        assertEquals("no hostile link may reach ITAD", emptyList<String>(), gameRequests)
    }

    private fun open(link: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link), context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        scenario = ActivityScenario.launch(intent)
    }

    private companion object {
        const val HADES = "018d937f-33f0-7200-80fc-87f769196c84"
        const val CELESTE = "018d937e-f5d4-7340-a3d3-31a1d4e1c3b2"
    }
}
