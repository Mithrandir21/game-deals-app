package pm.bam.gamedeals.common.ui.devices

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.components.DealListRow
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.ValveDevice

// Steam Deck and Linux: the chips on a deal row, seen and heard.
class DeviceChipRowTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun a_row_shows_its_chips_and_says_them_in_full() {
        composeTestRule.setContent {
            GameDealsTheme {
                DealListRow(
                    title = "Hades",
                    contentDescription = "Hades, \$4.99",
                    onClick = {},
                    salePrice = "\$4.99",
                    deviceChips = listOf(DeviceChip(ValveDevice.SteamDeck, top = true), DeviceChip(ValveDevice.SteamOsLinux, top = true), DeviceChip(ValveDevice.SteamMachine, top = false)),
                )
            }
        }

        composeTestRule.onNodeWithText("Deck ✓", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("SteamOS ✓", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Machine ~", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            "Hades, \$4.99, Verified on Steam Deck, Compatible on SteamOS / Linux, Playable on Steam Machine",
        ).assertIsDisplayed()
    }
}
