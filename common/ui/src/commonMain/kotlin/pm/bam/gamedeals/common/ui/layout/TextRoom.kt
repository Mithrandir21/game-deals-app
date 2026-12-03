package pm.bam.gamedeals.common.ui.layout

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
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

/**
 * PROTOTYPE, debug builds only, for the large-text review: where a stacked game row puts its picture. Removed once
 * Bam picks one. Not persisted.
 */
object StackedRowPrototype {
    /** False: a small picture beside the title. True: a full-width picture above it. */
    var pictureAbove: Boolean by mutableStateOf(false)
}
