package pm.bam.gamedeals.feature.home.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.share.ShareCardCapture
import pm.bam.gamedeals.common.ui.share.captureContent
import pm.bam.gamedeals.common.ui.share.rememberShareCardCapture
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.BiggestDrop
import pm.bam.gamedeals.domain.models.CollectedGames
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.LongestWait
import pm.bam.gamedeals.domain.models.WaitlistWins
import pm.bam.gamedeals.domain.models.YearGame
import pm.bam.gamedeals.domain.models.YearInDeals
import java.io.File
import kotlin.math.abs

/**
 * The shared year card as this phone's own graphics hardware draws it, for real-device runs: the image is the card's
 * size, fully opaque, shows the game covers (hardware bitmaps) and carries readable text, in light and dark themes.
 */
class YearInDealsCardPixelsTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    /** A plain magenta "cover", so the covers are easy to find in the captured image. */
    private val cover: String by lazy {
        val file = File(composeTestRule.activity.cacheDir, "year-pixels-cover.png")
        val bitmap = Bitmap.createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(AndroidColor.MAGENTA) }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        Uri.fromFile(file).toString()
    }

    private fun year(): YearInDeals {
        val hades = YearGame("hades", "Hades", GameArtwork(boxart = cover))
        val celeste = YearGame("celeste", "Celeste", GameArtwork(boxart = cover))
        return YearInDeals(
            year = 2026,
            collected = CollectedGames(count = 12, highlights = persistentListOf(hades, celeste)),
            fullPriceValue = "$340",
            waitlistWins = WaitlistWins(count = 3, biggestDrop = BiggestDrop(hades, cutPercent = 80, lowDenominated = "$4.99", regularDenominated = "$24.99")),
            longestWait = LongestWait(celeste, days = 412),
        )
    }

    @Test
    fun the_shared_year_card_shows_covers_and_text_on_a_solid_background_in_light_theme() = checkCard(dark = false)

    @Test
    fun the_shared_year_card_shows_covers_and_text_on_a_solid_background_in_dark_theme() = checkCard(dark = true)

    private fun checkCard(dark: Boolean) {
        val year = year()
        lateinit var capture: ShareCardCapture
        composeTestRule.setContent {
            GameDealsTheme(darkTheme = dark) {
                capture = rememberShareCardCapture()
                YearInDealsCard(
                    year = year,
                    modifier = Modifier.width(360.dp).testTag("card").captureContent(capture, MaterialTheme.colorScheme.background),
                )
            }
        }

        // The covers load asynchronously: capture again until they show.
        var image: Bitmap? = null
        runCatching {
            composeTestRule.waitUntil(15_000) {
                image = runBlocking { capture.capturePng() }?.let { BitmapFactory.decodeByteArray(it, 0, it.size) }
                image?.let { magentaPixels(it) > 2_000 } == true
            }
        }
        val bitmap = image ?: throw AssertionError("the year card couldn't be captured at all in 15 s")
        assertTrue("the covers show in the shared image (${magentaPixels(bitmap)} cover pixels)", magentaPixels(bitmap) > 2_000)

        val onScreen = composeTestRule.onNodeWithTag("card").fetchSemanticsNode().size
        assertTrue("image ${bitmap.width}×${bitmap.height} matches the card ${onScreen.width}×${onScreen.height}",
            abs(bitmap.width - onScreen.width) <= 1 && abs(bitmap.height - onScreen.height) <= 1)

        val pixels = pixels(bitmap)
        assertEquals("see-through pixels in the shared image", 0, pixels.count { AndroidColor.alpha(it) != 255 })

        val background = bitmap.getPixel(2, bitmap.height / 2)
        val inked = pixels.count { !isMagenta(it) && abs(luminance(it) - luminance(background)) > 90 }
        assertTrue("readable text on the card ($inked contrasting pixels)", inked > 1_500)
    }

    private fun pixels(bitmap: Bitmap) =
        IntArray(bitmap.width * bitmap.height).also { bitmap.getPixels(it, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height) }

    private fun magentaPixels(bitmap: Bitmap) = pixels(bitmap).count(::isMagenta)

    private fun isMagenta(pixel: Int) =
        AndroidColor.red(pixel) > 200 && AndroidColor.green(pixel) < 70 && AndroidColor.blue(pixel) > 200

    private fun luminance(pixel: Int) =
        (0.2126 * AndroidColor.red(pixel) + 0.7152 * AndroidColor.green(pixel) + 0.0722 * AndroidColor.blue(pixel)).toInt()
}
