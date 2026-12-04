package pm.bam.gamedeals.common.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
