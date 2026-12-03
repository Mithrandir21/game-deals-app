package pm.bam.gamedeals.common.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp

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

/** Shows [content] at [fontScale] times the user's text size, for previews and screen tests of large text. */
@Composable
fun ProvideTextScale(fontScale: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale), content = content)
}
