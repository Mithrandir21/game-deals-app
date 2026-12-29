package pm.bam.gamedeals.feature.home.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.layout.ProvideWindowWidth
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.repositories.wintersale.SaleLook
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleCandidate
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleDeal
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleDealFlag
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleDealTotals
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEvent
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEventState
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleGuideCard
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleGuideContent
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleGuideSection
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleGuideSectionKind
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleHub
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleHubStore
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleMoney
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleOffer
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSalePhase
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleShelf
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.assertNotShortened
import pm.bam.gamedeals.testing.largetext.assertTextFits

/**
 * The sale guide at 200% text, on the narrowest screen the app is designed for and at the iPhone SE's and 17's widths. From
 * the iPhone check of 29 Dec 2026: a store card's badge read "-8" for "-80%", "$12.00" lost its last digit, "Protocol"
 * and "IsThereAnyDeal" split mid-word, and store names, the list's line and offer end dates ended in "…".
 */
class SaleGuideLargeTextTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private var width by mutableStateOf(LARGE_TEXT_WIDTH)
    private var scale by mutableStateOf(LARGE_TEXT_FONT_SCALE)

    private fun show(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideWindowWidth(width) {
                    ProvideTextScale(scale) { Box(Modifier.width(width)) { content() } }
                }
            }
        }
    }

    /** Runs [check] at each width, and names the width when it fails. */
    private fun atEachWidth(widths: List<Dp> = listOf(LARGE_TEXT_WIDTH, 375.dp, 393.dp), check: () -> Unit) {
        val problems = widths.mapNotNull { w ->
            composeTestRule.runOnIdle { width = w }
            composeTestRule.waitForIdle()
            runCatching(check).exceptionOrNull()?.let { "at $w: ${it.message}" }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** Brings every part of the page's list on screen in turn and checks that its text fits. */
    private fun assertWholePageFits() {
        val page = composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst()
        val count = page.fetchSemanticsNode().config.getOrNull(SemanticsProperties.CollectionInfo)?.rowCount?.takeIf { it > 0 } ?: PAGE_ITEMS
        val problems = linkedSetOf<String>()
        for (index in 0 until count) {
            if (runCatching { page.performScrollToIndex(index) }.isFailure) break
            composeTestRule.waitForIdle()
            runCatching { composeTestRule.assertTextFits() }.exceptionOrNull()?.message?.lines()?.drop(1)?.let { problems += it }
        }
        check(problems.isEmpty()) { "\n" + problems.joinToString("\n") }
    }

    private fun scrollTo(text: String) {
        composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasText(text, substring = true))
    }

    @Test
    fun every_part_of_the_hub_fits() {
        show { WinterSaleHubContent(state = hubState(), onBack = {}) }
        atEachWidth { assertWholePageFits() }
    }

    @Test
    fun a_store_card_shows_its_whole_name() {
        show { WinterSaleHubContent(state = hubState(), onBack = {}) }
        atEachWidth {
            composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(STORES_ITEM)
            composeTestRule.waitForIdle()
            composeTestRule.assertNotShortened("Epic Game Store")
        }
    }

    // Left over from the first fix, found in the iPhone recheck of 29 Dec 2026: "Epic Ga…", "GreenM…", "GamesPlan…".
    @Test
    fun a_shelfs_cards_show_their_whole_store_names() {
        show { WinterSaleHubContent(state = hubState(), onBack = {}) }
        atEachWidth {
            val shortened = listOf("Metro Exodus" to "GreenManGaming", "Fallout: New Vegas" to "GamesPlanet US", "Hades" to "Epic Game Store")
                .mapNotNull { (title, store) ->
                    val card = hasContentDescription(title, substring = true)
                    composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(card)
                    composeTestRule.waitForIdle()
                    runCatching { composeTestRule.assertNotShortened(store, within = card) }.exceptionOrNull()?.message
                }
            check(shortened.isEmpty()) { shortened.joinToString() }
        }
    }

    // Store names shrink by different amounts, or not at all ("Steam"), and must not move the price under them.
    @Test
    fun a_shelfs_prices_line_up() {
        show { WinterSaleHubContent(state = hubState(), onBack = {}) }
        for (s in listOf(1.3f, LARGE_TEXT_FONT_SCALE)) {
            composeTestRule.runOnIdle { scale = s }
            atEachWidth(listOf(375.dp, 393.dp)) {
                composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToNode(hasContentDescription("Metro Exodus", substring = true))
                composeTestRule.waitForIdle()
                val tops = listOf("$12.49", "$14.99").map { price ->
                    composeTestRule.onNode(hasText(price), useUnmergedTree = true).fetchSemanticsNode().positionInRoot.y
                }
                check(tops[0] == tops[1]) { "at ${s}x the prices start at $tops" }
            }
        }
    }

    @Test
    fun a_store_list_shows_its_whole_name_and_line() {
        show { WinterSaleListContent(state = listState(), onBack = {}, nowEpochMillis = { NOW }) }
        atEachWidth {
            assertWholePageFits()
            composeTestRule.onAllNodes(hasScrollToIndexAction()).onFirst().performScrollToIndex(0)
            composeTestRule.waitForIdle()
            composeTestRule.assertNotShortened("Epic Game Store")
            composeTestRule.assertNotShortened(STORE_LINE)
        }
    }

    // One line under the name at normal size, as before; never in both places.
    @Test
    fun the_store_line_shows_once_at_either_size() {
        show { WinterSaleListContent(state = listState(), onBack = {}, nowEpochMillis = { NOW }) }
        for (s in listOf(1f, LARGE_TEXT_FONT_SCALE)) {
            composeTestRule.runOnIdle { scale = s; width = 393.dp }
            composeTestRule.waitForIdle()
            val shown = composeTestRule.onAllNodesWithText(STORE_LINE).fetchSemanticsNodes().size
            assertTrue("at ${s}x the line shows $shown times", shown == 1)
        }
    }

    @Test
    fun every_part_of_for_you_fits() {
        show { WinterSaleGuideContent(guideState(), onBack = {}, onPeek = {}, onRefresh = {}, onRetry = {}) }
        atEachWidth { assertWholePageFits() }
    }

    @Test
    fun an_offers_end_date_is_never_cut_at_normal_or_large_text() {
        show { WinterSaleGuideContent(guideState(), onBack = {}, onPeek = {}, onRefresh = {}, onRetry = {}) }
        for (s in listOf(1f, LARGE_TEXT_FONT_SCALE)) {
            composeTestRule.runOnIdle { scale = s }
            atEachWidth(listOf(LARGE_TEXT_WIDTH, 360.dp, 375.dp, 393.dp)) {
                scrollTo("Offer ends")
                composeTestRule.waitForIdle()
                val details = composeTestRule.onAllNodes(hasText("Offer ends", substring = true), useUnmergedTree = true).fetchSemanticsNodes()
                    .flatMap { it.config[SemanticsProperties.Text] }.map { it.text }.first { it.startsWith("Activates") }
                composeTestRule.assertNotShortened(details)
            }
        }
    }

    private fun event() = WinterSaleEventState.Available(
        WinterSaleEvent("steam-spring-2027", NOW - 2 * DAY, NOW - DAY, NOW + 9 * DAY + HOUR, "Spring Sale guide", "Soon.", "On.", "Spring Sale", SaleLook.Spring),
        WinterSalePhase.OnSale, NOW, usingCachedDocument = false,
    )

    private fun hubState(): WinterSaleHubState {
        val steam = WinterSaleHubStore(61, "Steam", 33_646, listOf(
            deal("raid", "Raid Protocol", 12.0, cut = 35),
            deal("copper", "Copper Harbor", 129.99, cut = 60, flag = WinterSaleDealFlag.NewLow),
            deal("bl2", "Borderlands 2", 4.99, cut = 90, flag = WinterSaleDealFlag.StoreLow),
        ))
        val stores = listOf(
            WinterSaleHubStore(16, "Epic Game Store", 3_127, listOf(deal("a", "A", 4.0, 80, shopId = 16), deal("b", "B", 4.0, 85, shopId = 16), deal("c", "C", 4.0, 95, shopId = 16))),
            WinterSaleHubStore(36, "GreenManGaming", 6_127, listOf(deal("d", "D", 4.0, 20, shopId = 36))),
            WinterSaleHubStore(64, "GamesPlanet US", null, listOf(deal("e", "E", 4.0, 100, shopId = 64))),
        )
        return WinterSaleHubState(
            event = event(),
            eventChecked = true,
            hub = WinterSaleHub(
                country = "US", includeAdult = false, steam = steam, otherStores = stores,
                allTimeLows = listOf(deal("metro", "Metro Exodus", 12.49, 90, WinterSaleDealFlag.AllTimeLow, 36), deal("rdr2", "Red Dead Redemption 2", 14.99, 75, WinterSaleDealFlag.AllTimeLow, 61)),
                bigCuts = listOf(deal("fallout", "Fallout: New Vegas", 1.99, 80, shopId = 64), deal("hades", "Hades", 9.99, 80, shopId = 16)),
                totals = WinterSaleDealTotals(40_773, 8), partial = true, loadedAtEpochMillis = NOW,
            ),
        )
    }

    private fun listState() = WinterSaleListState(
        shelf = WinterSaleShelf.Store(16),
        saleEndEpochMillis = NOW + 3 * DAY,
        saleName = "Spring Sale",
        look = SaleLook.Spring,
        storeName = "Epic Game Store",
        storeDeals = 33_646,
        deals = listOf(deal("metro", "Metro Exodus", 12.0, 90, WinterSaleDealFlag.AllTimeLow, 16)).toImmutableList(),
        loading = false,
        endReached = true,
    )

    private fun guideState() = WinterSaleGuideState(
        event = event(),
        content = WinterSaleGuideContent(
            "US", NOW,
            waitlist = WinterSaleGuideSection(WinterSaleGuideSectionKind.Waitlist, emptyList(), signInRequired = true),
            series = WinterSaleGuideSection(WinterSaleGuideSectionKind.Series, emptyList(), incomplete = true, checking = true),
            popular = WinterSaleGuideSection(WinterSaleGuideSectionKind.Popular, (1..7).map { card("game$it", "Red Dead Redemption $it") }),
        ),
        country = Country("US", "United States", "USD"),
        eventChecked = true,
    )

    private fun card(id: String, title: String): WinterSaleGuideCard {
        val offer = WinterSaleOffer(
            gameId = id, country = "US", shopId = 16, shopName = "Epic Game Store",
            price = WinterSaleMoney(12.0, "USD"), regular = WinterSaleMoney(59.99, "USD"), cutPercent = 80,
            url = "https://itad.link/$id", voucher = "SPRING15", activationLabels = listOf("Rockstar Games Launcher"),
            checkedAtEpochMillis = NOW, expiresAtEpochMillis = NOW + 5 * DAY, historicalLow = null,
        )
        return WinterSaleGuideCard(WinterSaleCandidate(id, title, GameArtwork(), offer, adult = false), listOf("Popular on ITAD"), adultAllowedOff = true, seriesNames = emptyList())
    }

    private fun deal(id: String, title: String, price: Double, cut: Int, flag: WinterSaleDealFlag? = null, shopId: Int = 61) = WinterSaleDeal(
        gameId = id, title = title, artwork = GameArtwork(), shopId = shopId,
        shopName = when (shopId) { 61 -> "Steam"; 16 -> "Epic Game Store"; 36 -> "GreenManGaming"; else -> "GamesPlanet US" },
        price = WinterSaleMoney(price, "USD"), regular = WinterSaleMoney(159.99, "USD"), cutPercent = cut, url = "https://itad.link/$id",
        voucher = null, flag = flag, mature = false,
    )

    private companion object {
        const val HOUR = 60L * 60 * 1000
        const val DAY = 24 * HOUR
        const val NOW = 1_805_623_200_000L
        const val STORE_LINE = "33,646 deals · top games, most popular first"

        /** The hub's items: header, For you, partial notice, "by store", Steam, then the other stores. */
        const val STORES_ITEM = 5

        /** More items than any of the pages has. */
        const val PAGE_ITEMS = 30
    }
}
