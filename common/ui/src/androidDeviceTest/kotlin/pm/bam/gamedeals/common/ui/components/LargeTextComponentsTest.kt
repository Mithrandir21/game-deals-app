package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.home.StatCard
import pm.bam.gamedeals.common.ui.home.StatCardRow
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.shell.GameDealsAppShell
import pm.bam.gamedeals.common.ui.shell.TopLevelDestination
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.assertTextFits
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertEquals
import pm.bam.gamedeals.common.ui.PreviewDeal
import pm.bam.gamedeals.testing.largetext.assertNotShortened

// Large text and zoom: shared pieces stay readable at 200% text on the narrowest width, and at normal size.
class LargeTextComponentsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun show(fontScale: Float, width: Dp, content: @Composable () -> Unit) {
        composeTestRule.setContent {
            GameDealsTheme { ProvideTextScale(fontScale) { Box(Modifier.width(width)) { content() } } }
        }
    }

    @Composable
    private fun Tiles() {
        StatCardRow(labels = listOf("Waitlisted", "Collected")) { cardModifier, iconAbove ->
            StatCard(label = "Waitlisted", value = "7", icon = Icons.Filled.Bookmark, modifier = cardModifier, iconAbove = iconAbove)
            StatCard(label = "Collected", value = "1", icon = Icons.Filled.LibraryAddCheck, modifier = cardModifier, iconAbove = iconAbove)
        }
    }

    @Composable
    private fun SwitchRow() {
        SwitchListItem(
            headline = { Text("Background alerts") },
            supporting = { Text("Get waitlist and followed-series deal alerts, even when the app is closed") },
            switch = { Switch(checked = true, onCheckedChange = {}) },
        )
    }

    @Test
    fun count_tiles_fit_at_200_percent_text() {
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) { Tiles() }
        composeTestRule.assertTextFits()
    }

    @Test
    fun count_tiles_fit_at_normal_size() {
        show(1f, 360.dp) { Tiles() }
        composeTestRule.assertTextFits()
    }

    @Test
    fun a_switch_row_fits_at_200_percent_text() {
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) { SwitchRow() }
        composeTestRule.onNodeWithText("Background alerts").assertIsDisplayed()
        composeTestRule.assertTextFits()
    }

    @Composable
    private fun Shell(selected: TopLevelDestination) {
        GameDealsAppShell(
            selectedTab = selected,
            showTopBar = false,
            showBottomBar = true,
            onSelectTab = {},
            activeSearchQuery = null,
            onSearchSubmit = {},
            onSearchClosed = {},
            showNotifications = false,
            notificationUnreadCount = 0,
            onOpenNotifications = {},
            content = { Text("Content") },
        )
    }

    // iPhone check of 1.8.0: tab names ended in "…" ("Giveaw…", "Acco…").
    @Test
    fun at_200_percent_text_the_current_tab_shows_its_whole_name() {
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) { Shell(TopLevelDestination.GIVEAWAYS) }
        composeTestRule.assertNotShortened("Giveaways")
        composeTestRule.assertTextFits()
    }

    @Test
    fun at_150_percent_text_every_shown_tab_name_is_whole() {
        show(1.5f, 375.dp) { Shell(TopLevelDestination.ACCOUNT) }
        composeTestRule.assertNotShortened("Account")
        listOf("Home", "Deals", "Giveaways").forEach { name ->
            if (composeTestRule.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) {
                composeTestRule.assertNotShortened(name)
            }
        }
        composeTestRule.assertTextFits()
    }

    // iPhone check of 1.8.0: "Connect your IsThereAnyDeal account" split the name as "IsThereAny" / "Deal".
    @Test
    fun at_200_percent_text_a_long_name_that_fits_a_line_stays_whole() {
        val text = "Connect your IsThereAnyDeal account"
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) {
            BreakableText(text, style = MaterialTheme.typography.labelLarge)
        }
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        val start = layout.layoutInput.text.text.indexOf("IsThereAnyDeal")
        assertEquals(layout.getLineForOffset(start), layout.getLineForOffset(start + "IsThereAnyDeal".length - 1), "the name is split across lines")
    }

    // iPhone check of 1.8.0: on two cards side by side, the badges ran off the card's edge.
    @Test
    fun at_150_percent_text_a_featured_cards_badges_stay_on_the_card() {
        show(1.5f, 168.dp) {
            DealHeroTile(
                deal = PreviewDeal.copy(
                    title = "Clair Obscur: Expedition 33",
                    salePriceDenominated = "\$3.49",
                    normalPriceDenominated = "\$49.99",
                    savings = 93.0,
                    isLowestEver = true,
                ),
                storeName = "GreenManGaming",
                contentDescription = "Featured deal",
                onClick = {},
                isRare = true,
            )
        }
        composeTestRule.onNodeWithText("Rare", useUnmergedTree = true).assertExists()
        composeTestRule.assertTextFits()
    }

    @Test
    fun at_200_percent_text_every_tab_keeps_a_name() {
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) {
            GameDealsAppShell(
                selectedTab = TopLevelDestination.HOME,
                showTopBar = false,
                showBottomBar = true,
                onSelectTab = {},
                activeSearchQuery = null,
                onSearchSubmit = {},
                onSearchClosed = {},
                showNotifications = false,
                notificationUnreadCount = 0,
                onOpenNotifications = {},
                content = { Text("Content") },
            )
        }
        composeTestRule.onNodeWithContentDescription("Account").assertExists()
        composeTestRule.onNodeWithContentDescription("Giveaways").assertExists()
    }
}
