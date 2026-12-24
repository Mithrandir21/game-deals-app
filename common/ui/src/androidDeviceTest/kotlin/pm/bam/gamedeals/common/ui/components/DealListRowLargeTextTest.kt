package pm.bam.gamedeals.common.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertFailsWith
import pm.bam.gamedeals.common.ui.devices.DeviceChip
import pm.bam.gamedeals.common.ui.devices.DeviceMark
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.assertTextFits

// Large text and zoom: the game row stays readable at 200% text on the narrowest width, and is unchanged at normal size.
class DealListRowLargeTextTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    @Composable
    private fun Row(fontScale: Float, width: Dp) {
        GameDealsTheme {
            ProvideTextScale(fontScale) {
                Box(Modifier.width(width)) {
                    DealListRow(
                        title = "Clair Obscur: Expedition 33",
                        contentDescription = "Clair Obscur: Expedition 33, \$38.99",
                        onClick = {},
                        salePrice = "\$38.99",
                        regularPrice = "\$49.99",
                        discountPercent = 80,
                        isRare = true,
                        isNewHistoricalLow = true,
                        storeName = "GreenManGaming",
                        reviewText = "95% positive",
                        deviceChips = listOf(DeviceChip(PlayDevice.Mac, DeviceMark.Version), DeviceChip(PlayDevice.LinuxPc, DeviceMark.Proton), DeviceChip(PlayDevice.SteamDeck, DeviceMark.Playable), DeviceChip(PlayDevice.SteamMachine, DeviceMark.Top)),
                    )
                }
            }
        }
    }

    @Test
    fun at_200_percent_text_on_the_narrowest_width_every_word_fits() {
        composeTestRule.setContent { Row(LARGE_TEXT_FONT_SCALE, LARGE_TEXT_WIDTH) }

        composeTestRule.onNodeWithText("Clair Obscur: Expedition 33", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("\$38.99", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.assertTextFits()
    }

    @Test
    fun at_normal_size_the_row_keeps_its_review_line() {
        composeTestRule.setContent { Row(1f, 360.dp) }

        composeTestRule.onNodeWithText("95% positive", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("GreenManGaming", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.assertTextFits()
    }

    @Test
    fun the_check_catches_a_word_split_mid_way() {
        composeTestRule.setContent {
            GameDealsTheme { ProvideTextScale(LARGE_TEXT_FONT_SCALE) { Box(Modifier.width(48.dp)) { Text("Waitlisted") } } }
        }

        assertFailsWith<IllegalStateException> { composeTestRule.assertTextFits() }
    }

    @Test
    fun the_check_catches_text_running_off_its_card() {
        composeTestRule.setContent {
            GameDealsTheme {
                Box(Modifier.width(48.dp).clipToBounds().semantics { contentDescription = "Card" }) {
                    Text("Waitlisted", softWrap = false, modifier = Modifier.wrapContentWidth(align = Alignment.Start, unbounded = true))
                }
            }
        }

        assertFailsWith<IllegalStateException> { composeTestRule.assertTextFits() }
    }
}
