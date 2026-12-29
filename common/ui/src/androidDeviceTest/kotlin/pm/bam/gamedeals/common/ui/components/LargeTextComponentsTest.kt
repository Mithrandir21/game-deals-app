package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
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
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import kotlin.test.assertEquals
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
            // As on the Account screen, whose description has a hyphenated word.
            supporting = { Text(breakAfterHyphens("Get waitlist and followed-series deal alerts, even when the app is closed")) },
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
        composeTestRule.onNode(hasText(text) or hasContentDescription(text)).fetchSemanticsNode()
            .config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        // The drawn name, with any break points added inside it.
        val name = Regex("Is\u200B?There\u200B?Any\u200B?Deal").find(layout.layoutInput.text.text)!!.range
        assertEquals(layout.getLineForOffset(name.first), layout.getLineForOffset(name.last), "the name is split across lines")
    }

    // iPhone re-check of 1.8.1: the game page's store cards cut names with "…" ("GreenManGa…") at large text.
    @Test
    fun at_200_percent_text_a_fitted_name_is_never_cut_short() {
        show(LARGE_TEXT_FONT_SCALE, 120.dp) { FitText("GreenManGaming") }
        composeTestRule.assertNotShortened("GreenManGaming")
        composeTestRule.assertTextFits()
    }

    // Android 14 enlarges big text by less than small text, so 77% of a title's sp size is more than 77% of its width: a
    // store list's title still ended in "…" after it was shrunk to fit (Pixel 5, December 2026).
    @Test
    fun at_200_percent_text_a_title_shrunk_a_lot_is_never_cut_short() {
        show(LARGE_TEXT_FONT_SCALE, 213.dp) {
            FitText("Epic Game Store", style = MaterialTheme.typography.titleLarge, minScale = 0.5f)
        }
        composeTestRule.assertNotShortened("Epic Game Store")
        composeTestRule.assertTextFits()
    }

    // Test Lab, December 2026: on 2.625-density phones the fit check measured a whole "Community" tab as 448 px wide in
    // its 357 px box. Text in a scrolling tab row is centred in an unbounded layout, where its edges are rounded off.
    @Test
    fun at_200_percent_text_whole_names_in_a_scrolling_tab_row_count_as_fitting() {
        show(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) {
            ScrollableTabRow(selectedTabIndex = 0, edgePadding = 0.dp) {
                listOf("Deal", "About", "Community").forEachIndexed { index, name ->
                    Tab(selected = index == 0, onClick = {}, text = { Text(name, maxLines = 1) })
                }
            }
        }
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
