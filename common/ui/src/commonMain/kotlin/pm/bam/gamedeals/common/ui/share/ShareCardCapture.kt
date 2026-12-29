package pm.bam.gamedeals.common.ui.share

import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Turns a composable that is on screen (a deal card, a year card) into a PNG for [pm.bam.gamedeals.common.ui.platform.PlatformActions.shareImage].
 *
 * ```
 * val capture = rememberShareCardCapture()
 * DealCard(modifier = Modifier.captureContent(capture, MaterialTheme.colorScheme.background))
 * Button(onClick = { scope.launch { capture.capturePng()?.let { actions.shareImage(it, link) } } }) { … }
 * ```
 *
 * The card is captured exactly as drawn, at the screen's density, so it must be fully laid out and showing.
 */
@Stable
class ShareCardCapture internal constructor(internal val layer: GraphicsLayer) {

    /** The card as PNG bytes, or `null` if it hasn't been drawn yet or couldn't be encoded. */
    suspend fun capturePng(): ByteArray? = try {
        val bitmap = layer.captureImage()
        // Encoding a card-sized PNG takes long enough to stall a frame, and the caller is usually on the UI thread.
        if (bitmap.width == 0 || bitmap.height == 0) null else withContext(Dispatchers.Default) { bitmap.encodePng() }.takeIf { it.isNotEmpty() }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
}

@Composable
fun rememberShareCardCapture(): ShareCardCapture {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ShareCardCapture(layer) }
}

/**
 * Records everything this element draws into [capture], and still draws it on screen as normal.
 *
 * [background] fills the image behind the content. Pass the colour the card sits on: the shared image then has no
 * see-through pixels, which matters because chat apps that convert images to JPEG (WhatsApp, for one) turn them black,
 * so a rounded card would arrive with black corners.
 */
fun Modifier.captureContent(capture: ShareCardCapture, background: Color): Modifier = drawWithContent {
    capture.layer.record {
        drawRect(background)
        this@drawWithContent.drawContent()
    }
    drawLayer(capture.layer)
}

/**
 * Shows [card] at the user's text size but captures it for sharing at normal text size, so the shared image looks the
 * same for every recipient (large text and zoom). At normal text size the card on screen is the one captured; at any
 * other size a normal-size copy is drawn behind it (covered, cut to the shown card's size, and silent for screen
 * readers) and that copy is captured. [card] gets the modifier to use and whether that copy is the captured one.
 */
@Composable
fun ShareCardFrame(
    capture: ShareCardCapture,
    background: Color,
    modifier: Modifier = Modifier,
    card: @Composable (cardModifier: Modifier, captured: Boolean) -> Unit,
) {
    if (LocalDensity.current.fontScale == 1f) {
        Box(modifier) { card(Modifier.fillMaxWidth().captureContent(capture, background), true) }
        return
    }
    Layout(
        contents = listOf(
            {
                Box(Modifier.clearAndSetSemantics { }) {
                    ProvideTextScale(1f) { card(Modifier.fillMaxWidth().captureContent(capture, background), true) }
                }
            },
            { Box(Modifier.background(background)) { card(Modifier.fillMaxWidth(), false) } },
        ),
        modifier = modifier.clipToBounds(),
    ) { (copy, shown), constraints ->
        val copyPlaceable = copy.first().measure(constraints.copy(minHeight = 0))
        val shownPlaceable = shown.first().measure(constraints)
        layout(shownPlaceable.width, shownPlaceable.height) {
            copyPlaceable.place(0, 0)
            shownPlaceable.place(0, 0)
        }
    }
}

/** PNG bytes for this bitmap; empty if the platform encoder fails. */
internal expect fun ImageBitmap.encodePng(): ByteArray

/** What this layer last recorded, as a bitmap: [GraphicsLayer.toImageBitmap], except where that comes out wrong. */
internal expect suspend fun GraphicsLayer.captureImage(): ImageBitmap
