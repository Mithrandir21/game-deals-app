package pm.bam.gamedeals.common.ui.devices

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.components.DealListRow
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.PlayDevice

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
                    deviceChips = listOf(DeviceChip(PlayDevice.SteamDeck, DeviceMark.Top), DeviceChip(PlayDevice.SteamOs, DeviceMark.Top), DeviceChip(PlayDevice.SteamMachine, DeviceMark.Playable)),
                )
            }
        }

        composeTestRule.onNodeWithText("Deck", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("SteamOS", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Machine", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription(
            "Hades, \$4.99, Verified on Steam Deck, Compatible on SteamOS / Linux, Playable on Steam Machine",
        ).assertIsDisplayed()
    }

    @Test
    fun mac_and_linux_versions_and_proton_are_told_apart_seen_and_heard() {
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalDeviceFeature provides DeviceFeature(enabled = true, computers = true)) {
                    Column {
                        DealListRow(
                            title = "Hades",
                            contentDescription = "Hades",
                            onClick = {},
                            deviceChips = listOf(DeviceChip(PlayDevice.Mac, DeviceMark.Version), DeviceChip(PlayDevice.LinuxPc, DeviceMark.Version), DeviceChip(PlayDevice.SteamOs, DeviceMark.Top)),
                        )
                        DealListRow(
                            title = "Celeste",
                            contentDescription = "Celeste",
                            onClick = {},
                            deviceChips = listOf(DeviceChip(PlayDevice.LinuxPc, DeviceMark.Proton)),
                        )
                    }
                }
            }
        }

        composeTestRule.onNodeWithText("Mac", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Linux", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Linux via Proton", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Hades, Mac version, Linux version, Compatible on SteamOS").assertIsDisplayed()
        composeTestRule.onNodeWithContentDescription("Celeste, Runs on Linux through Proton, by Valve's SteamOS rating").assertIsDisplayed()
    }
}
