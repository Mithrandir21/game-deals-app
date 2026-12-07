package pm.bam.gamedeals.common.ui.share

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import java.io.File
import kotlin.math.abs

/**
 * The shared deal card as this phone's own graphics hardware draws it, for real-device runs. The game's art loads as a
 * hardware bitmap, which some phones and old Android versions can't copy into an image. The shared image must be the
 * card's size, fully opaque, show the art, and carry readable text, in light and dark themes.
 */
class ShareCardPixelsTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** A plain magenta "cover", so the art is easy to find in the captured image. */
    private val art: File by lazy {
        File(context.cacheDir, "share-pixels-art.png").apply {
            val bitmap = Bitmap.createBitmap(600, 338, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.MAGENTA) }
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun card() = DealShareCard(
        title = "Hades",
        coverUrl = Uri.fromFile(art).toString(),
        priceDenominated = "$8.99",
        regularDenominated = "$24.99",
        cutPercent = 64,
        storeName = "Steam",
        isNewHistoricalLow = false,
        isLowestEver = true,
        isStoreLow = false,
        endsAtEpochMs = 1_796_000_000_000,
        link = "https://gamedeals.bam.pm/g/018d937f-33f0-7200-80fc-87f769196c84",
    )

    @Test
    fun the_shared_deal_card_shows_its_art_and_text_on_a_solid_background_in_light_theme() = checkCard(dark = false)

    @Test
    fun the_shared_deal_card_shows_its_art_and_text_on_a_solid_background_in_dark_theme() = checkCard(dark = true)

    private fun checkCard(dark: Boolean) {
        lateinit var capture: ShareCardCapture
        composeTestRule.setContent {
            GameDealsTheme(darkTheme = dark) {
                capture = rememberShareCardCapture()
                DealShareCardView(
                    card = card(),
                    modifier = Modifier.width(360.dp).testTag("card").captureContent(capture, MaterialTheme.colorScheme.background),
                )
            }
        }

        // The art loads asynchronously: capture again until the art area shows the test colour.
        var image: Bitmap? = null
        runCatching {
            composeTestRule.waitUntil(15_000) {
                image = runBlocking { capture.capturePng() }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                image?.let { isMagenta(it.getPixel(it.width * 4 / 5, it.width * 9 / 32)) } == true
            }
        }
        val bitmap = image ?: throw AssertionError("the card couldn't be captured at all in 15 s")
        assertTrue("the art shows in the shared image", isMagenta(bitmap.getPixel(bitmap.width * 4 / 5, bitmap.width * 9 / 32)))

        val onScreen = composeTestRule.onNodeWithTag("card").fetchSemanticsNode().size
        assertTrue("image ${bitmap.width}×${bitmap.height} matches the card ${onScreen.width}×${onScreen.height}",
            abs(bitmap.width - onScreen.width) <= 1 && abs(bitmap.height - onScreen.height) <= 1)

        val pixels = IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }
        val seeThrough = pixels.count { AndroidColor.alpha(it) != 255 }
        if (seeThrough != 0) keepForLab("deal-card-${if (dark) "dark" else "light"}", bitmap)
        assertEquals("see-through pixels in the shared image", 0, seeThrough)

        // Below the art: the title, price and store. Enough pixels must stand out from the card's background.
        val belowArt = bitmap.width * 9 / 16 + 4
        val background = bitmap.getPixel(bitmap.width / 2, bitmap.height - 2)
        var inked = 0
        for (y in belowArt until bitmap.height) for (x in 0 until bitmap.width) {
            if (abs(luminance(bitmap.getPixel(x, y)) - luminance(background)) > 90) inked++
        }
        assertTrue("readable text below the art ($inked contrasting pixels)", inked > 1_000)
    }

    private fun isMagenta(pixel: Int) =
        AndroidColor.red(pixel) > 200 && AndroidColor.green(pixel) < 70 && AndroidColor.blue(pixel) > 200

    private fun luminance(pixel: Int) =
        (0.2126 * AndroidColor.red(pixel) + 0.7152 * AndroidColor.green(pixel) + 0.0722 * AndroidColor.blue(pixel)).toInt()
}
