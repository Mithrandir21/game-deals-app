package pm.bam.gamedeals.common.ui.devices

import pm.bam.gamedeals.domain.models.PlayDevice
import androidx.compose.ui.test.assertIsOn
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.layout.LocalAppTextScale
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.assertTextFits

// Steam Deck and Linux: the "Where do you play?" sheet.
class MyDevicesSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // iPhone design review, 11 Dec 2026: on an iPhone SE the sheet opened half height, with Save and "None of these"
    // below the screen's edge until it was dragged up. Large text does the same on a bigger phone. On a phone too short
    // for the whole sheet even at full height (the 504 dp Fujitsu F-01L, Test Lab 12 Dec), the sheet scrolls to them.
    @Test
    fun at_large_text_the_sheet_opens_with_its_buttons_on_screen() {
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalAppTextScale provides LARGE_TEXT_FONT_SCALE, LocalDeviceFeature provides sixChoices) {
                    MyDevicesSheet(onDismiss = {})
                }
            }
        }

        if (runCatching { composeTestRule.onNodeWithText("Save").assertIsDisplayed() }.isFailure) {
            // Too tall for this screen even at full height: then it must have opened at full height, with its title near
            // the top (half height puts it about halfway down), and scroll to its buttons.
            val screenHeight = composeTestRule.onAllNodes(isRoot()).fetchSemanticsNodes().maxOf { it.size.height }
            val titleTop = composeTestRule.onNodeWithText("Where do you play?").fetchSemanticsNode().positionInWindow.y
            assertTrue("the sheet opened with its title ${titleTop.toInt()} px down a $screenHeight px screen", titleTop < screenHeight / 4f)
            composeTestRule.onNodeWithText("Save").performScrollTo().assertIsDisplayed()
        }
        composeTestRule.onNodeWithText("None of these").performScrollTo().assertIsDisplayed()
    }

    // Fujitsu F-01L (320 dp), Test Lab 12 Dec 2026: "None of these" took the row and Save's label broke to "Sav" / "e".
    @Test
    fun at_large_text_on_the_narrowest_screen_every_word_stays_whole() {
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                    CompositionLocalProvider(LocalDeviceFeature provides sixChoices) {
                        Box(Modifier.width(LARGE_TEXT_WIDTH).verticalScroll(rememberScrollState())) {
                            MyDevicesSheetContent(selected = emptySet(), onChange = {}, onNone = {}, onSave = {})
                        }
                    }
                }
            }
        }

        composeTestRule.assertTextFits()
    }

    @Test
    fun the_picker_offers_every_device_while_the_computers_are_on_and_valves_alone_otherwise() {
        var feature by mutableStateOf(sixChoices)
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalDeviceFeature provides feature) { MyDevicesPicker(selected = setOf(PlayDevice.LinuxPc, PlayDevice.SteamOs), onChange = {}) }
            }
        }
        val computers = listOf("Windows PC", "Mac", "Linux PC", "Other SteamOS device")
        (computers + listOf("Steam Deck", "Steam Machine")).forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
        composeTestRule.onNodeWithText("Linux PC").assertIsOn()

        feature = DeviceFeature(enabled = true)
        composeTestRule.waitForIdle()

        computers.forEach { composeTestRule.onNodeWithText(it).assertDoesNotExist() }
        listOf("Steam Deck", "SteamOS / Linux", "Steam Machine").forEach { composeTestRule.onNodeWithText(it).assertIsDisplayed() }
    }

    private val sixChoices = DeviceFeature(enabled = true, computers = true)
}
