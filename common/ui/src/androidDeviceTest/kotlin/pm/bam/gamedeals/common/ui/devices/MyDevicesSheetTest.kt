package pm.bam.gamedeals.common.ui.devices

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.layout.LocalAppTextScale
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE

// Steam Deck and Linux: the "Where do you play?" sheet.
class MyDevicesSheetTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    // iPhone design review, 11 Dec 2026: on an iPhone SE the sheet opened half height, with Save and "None of these"
    // below the screen's edge until it was dragged up. Large text does the same on a bigger phone.
    @Test
    fun at_large_text_the_sheet_opens_with_its_buttons_on_screen() {
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalAppTextScale provides LARGE_TEXT_FONT_SCALE) {
                    MyDevicesSheet(onDismiss = {})
                }
            }
        }

        composeTestRule.onNodeWithText("Save").assertIsDisplayed()
        composeTestRule.onNodeWithText("None of these").assertIsDisplayed()
    }
}
