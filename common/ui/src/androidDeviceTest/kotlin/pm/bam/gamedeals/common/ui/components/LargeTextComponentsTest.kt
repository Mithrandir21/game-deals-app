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
