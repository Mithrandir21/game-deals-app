package pm.bam.gamedeals.common.ui.layout

import kotlin.math.ceil
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.WindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.isSpecified

/**
 * Large text and zoom: the width [sample] takes in [style] at the user's current text size. Components compare it
 * with the width they have, to decide when to switch to their stacked layout. Measuring real text (rather than
 * reading the font scale) follows Android's nonlinear font scaling and iOS's text sizes alike, and display zoom
 * shows up as less width.
 */
@Composable
fun rememberTextWidth(sample: String, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 4)
    val density = LocalDensity.current
    return remember(sample, style, density) {
        with(density) { measurer.measure(sample, style, maxLines = 1, softWrap = false).size.width.toDp() }
    }
}

/** The height of one line in [style] at the user's current text size. */
@Composable
fun rememberLineHeight(style: TextStyle): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 1)
    val density = LocalDensity.current
    return remember(style, density) { with(density) { measurer.measure("X", style, maxLines = 1).size.height.toDp() } }
}

/**
 * [lines] at normal text size, growing with the user's text size so about as much of a title still shows (two lines
 * become four at 200%). For titles capped at a few lines, which large text otherwise cut short with "…".
 */
@Composable
fun scaledMaxLines(lines: Int): Int = ceil(lines * LocalDensity.current.fontScale.coerceAtLeast(1f)).toInt()

/** The width the widest of [samples] takes in [style] at the user's current text size; zero for none. */
@Composable
fun rememberWidestTextWidth(samples: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer(cacheSize = 8)
    val density = LocalDensity.current
    return remember(samples, style, density) {
        with(density) {
            samples.maxOfOrNull { measurer.measure(it, style, maxLines = 1, softWrap = false).size.width }?.toDp() ?: 0.dp
        }
    }
}

/**
 * This style at [scale] of its size, letter spacing included, so text measured in this style takes exactly [scale] of
 * the width. Spacing set in sp doesn't shrink with the font on its own: "Giveaways" shrunk to its measured room came out
 * a few pixels wider and ended in "…" (Android 8 at 200% text, found in Test Lab).
 *
 * Shrunk as shown on screen ([density]), not in sp: from Android 14 the system enlarges big text by less than small text,
 * so a smaller sp size gives back some of the shrinking.
 */
fun TextStyle.shrunkTo(scale: Float, density: Density): TextStyle = with(density) {
    copy(
        fontSize = when {
            !fontSize.isSpecified -> fontSize
            fontSize.isSp -> (fontSize.toPx() * scale).toSp()
            else -> fontSize * scale
        },
        letterSpacing = if (letterSpacing.isSp) (letterSpacing.toPx() * scale).toSp() else letterSpacing,
    )
}

/** Shows [content] with text at [fontScale] (replacing the user's text size): previews, tests, and iPhone's own sizes. */
@Composable
fun ProvideTextScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
}

/**
 * Shows [content] as if the window were [width] wide, for previews and screen tests of large text and zoom: screens
 * that size themselves from the window (rather than their own box) then lay out as on the narrowest phone.
 */
@Composable
fun ProvideWindowWidth(width: Dp, content: @Composable () -> Unit) {
    val window = LocalWindowInfo.current
    val widthPx = with(LocalDensity.current) { width.roundToPx() }
    val narrow = remember(window, widthPx, width) {
        object : WindowInfo {
            override val isWindowFocused: Boolean get() = window.isWindowFocused
            override val containerSize: IntSize get() = IntSize(widthPx, window.containerSize.height)
            override val containerDpSize: DpSize get() = DpSize(width, window.containerDpSize.height)
        }
    }
    CompositionLocalProvider(LocalWindowInfo provides narrow, content = content)
}

/** The text scale the app sets itself (iPhone, see [IosTextSize]), or null where the platform's own applies (Android). */
val LocalAppTextScale = compositionLocalOf<Float?> { null }

/**
 * Re-applies the app's own text scale ([LocalAppTextScale]) inside a bottom sheet, dialog or menu. On iPhone those
 * open in a layer of their own that takes the system's scale back (about 1.5x at AX2 instead of the app's 2x), and
 * don't follow a change while open. Does nothing on Android.
 */
@Composable
fun KeepAppTextScale(content: @Composable () -> Unit) {
    val scale = LocalAppTextScale.current
    if (scale == null) content() else ProvideTextScale(scale, content)
}
