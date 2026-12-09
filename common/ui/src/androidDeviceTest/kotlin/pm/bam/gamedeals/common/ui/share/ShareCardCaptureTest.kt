package pm.bam.gamedeals.common.ui.share

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** What [ShareCardCapture] hands to the share sheet: a real PNG of the card, with no see-through corners. */
class ShareCardCaptureTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun a_drawn_card_becomes_a_png_with_a_solid_background_behind_its_rounded_corners() {
        lateinit var capture: ShareCardCapture
        composeTestRule.setContent {
            capture = rememberShareCardCapture()
            Box(
                modifier = Modifier
                    .size(160.dp, 90.dp)
                    .captureContent(capture, Color.White)
                    .background(Color(0xFF3355AA), RoundedCornerShape(24.dp)),
            ) { Text("Hades") }
        }
        composeTestRule.waitForIdle()

        val png = runBlocking { capture.capturePng() }

        assertNotNull(png)
        val bitmap = BitmapFactory.decodeByteArray(png, 0, png!!.size)
        assertNotNull("decodes as an image", bitmap)
        assertTrue(bitmap.width > 0 && bitmap.height > 0)
        // The corner sits outside the rounded card, so it shows the background colour, fully opaque.
        if (bitmap.getPixel(0, 0) != Color.White.toArgb() || bitmap.getPixel(bitmap.width / 2, bitmap.height - 4) != Color(0xFF3355AA).toArgb()) {
            keepForLab("plain-card", bitmap)
        }
        assertEquals(Color.White.toArgb(), bitmap.getPixel(0, 0))
        assertEquals(Color(0xFF3355AA).toArgb(), bitmap.getPixel(bitmap.width / 2, bitmap.height - 4))
    }

    @Test
    fun a_card_that_was_never_drawn_gives_no_image() {
        lateinit var capture: ShareCardCapture
        composeTestRule.setContent { capture = rememberShareCardCapture() }
        composeTestRule.waitForIdle()

        assertNull(runBlocking { capture.capturePng() })
    }

    @Test
    fun the_shared_image_is_the_same_size_at_any_text_size() {
        // Large text and zoom: the image goes to other people, so it always renders at normal text size.
        lateinit var normal: ShareCardCapture
        lateinit var large: ShareCardCapture
        composeTestRule.setContent {
            normal = rememberShareCardCapture()
            large = rememberShareCardCapture()
            Column {
                listOf(1f to normal, 2f to large).forEach { (fontScale, capture) ->
                    ProvideTextScale(fontScale) {
                        Box(Modifier.width(320.dp)) {
                            ShareCardFrame(capture = capture, background = Color.White) { cardModifier, _ ->
                                Column(cardModifier.background(Color(0xFF3355AA)).padding(16.dp)) {
                                    Text("Clair Obscur: Expedition 33")
                                    Text("\$38.99 at GreenManGaming")
                                }
                            }
                        }
                    }
                }
            }
        }
        composeTestRule.waitForIdle()

        fun bitmap(capture: ShareCardCapture) = runBlocking { capture.capturePng() }!!.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
        val normalImage = bitmap(normal)
        val largeImage = bitmap(large)
        assertEquals(normalImage.width, largeImage.width)
        assertEquals(normalImage.height, largeImage.height)
    }
}
