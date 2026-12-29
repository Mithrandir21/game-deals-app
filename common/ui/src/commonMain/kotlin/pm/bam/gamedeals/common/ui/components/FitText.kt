package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import pm.bam.gamedeals.common.ui.layout.shrunkTo

/**
 * [text] on one line, shrinking to as little as [minScale] of its size to fit. When even that is too wide (large
 * text), it wraps instead, keeping long names whole where a line can hold them ([BreakableText]); it never ends in
 * "…". Measured here rather than with automatic text sizing, which on iPhone cut the text with "…" instead of
 * shrinking it ("GreenManGa…").
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    minScale: Float = 0.7f,
) {
    val shown = if (color == Color.Unspecified) style else style.copy(color = color)
    BoxWithConstraints(modifier) {
        val full = rememberTextWidth(text, shown)
        when {
            // Already sized to fit. The "…" mode only guards against rounding (a plain clip reported a false overflow
            // a few pixels wide); a test fails if "…" ever shows.
            maxWidth == Dp.Infinity || full <= maxWidth ->
                Text(text = text, style = shown, maxLines = 1, overflow = TextOverflow.Ellipsis)
            shown.fontSize.isSp && full * minScale <= maxWidth -> Text(
                text = text,
                style = shown.shrunkTo(maxWidth / full * FIT_MARGIN, LocalDensity.current),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            else -> BreakableText(text = text, style = shown)
        }
    }
}

/** A little under the exact fit, so rounding never leaves the last letter a pixel too wide. */
private const val FIT_MARGIN = 0.98f
