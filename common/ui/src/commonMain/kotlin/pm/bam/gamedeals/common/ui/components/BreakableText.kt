package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints

/**
 * Large text and zoom: [text] whose long joined-up words (such as "IsThereAnyDeal") stay whole, moving to a line of
 * their own when needed. Only a word too wide for a whole line breaks, and then between its parts ("IsThereAny" /
 * "Deal") rather than at any letter. Screen readers read [text] as written; the drawn text stays visible to the
 * large-text test check.
 */
@Composable
fun BreakableText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    textAlign: TextAlign = TextAlign.Unspecified,
) {
    BoxWithConstraints(modifier) {
        val measurer = rememberTextMeasurer(cacheSize = 4)
        val density = LocalDensity.current
        val lineWidth = constraints.maxWidth
        val shown = remember(text, style, lineWidth, density) {
            if (lineWidth == Constraints.Infinity) text
            else softBreakLongWords(text) { word -> measurer.measure(word, style, maxLines = 1, softWrap = false).size.width > lineWidth }
        }
        // Only when break points were added: screen readers get the name as written.
        Text(
            text = shown,
            style = style,
            textAlign = textAlign,
            modifier = if (shown != text) Modifier.semantics { contentDescription = text } else Modifier,
        )
    }
}

/**
 * Adds an invisible break point before each capital inside words of [LONG_WORD] letters or more that are [tooWide]
 * for a line of their own; other words are left whole.
 */
internal fun softBreakLongWords(text: String, tooWide: (String) -> Boolean = { true }): String =
    text.split(' ').joinToString(" ") { word ->
        if (word.length < LONG_WORD || !tooWide(word)) word
        else buildString {
            word.forEachIndexed { i, c ->
                if (i > 0 && c.isUpperCase() && word[i - 1].isLowerCase()) append(ZERO_WIDTH_SPACE)
                append(c)
            }
        }
    }

/**
 * [text] with an invisible break point after each hyphen or slash between two letters ("followed-series"). At large
 * text, a hyphenated word too wide for the rest of its line otherwise breaks at a letter ("followed-serie" / "s"):
 * Android's line breaker doesn't break after the hyphen on its own. A word that fits stays whole.
 */
fun breakAfterHyphens(text: String): String = buildString {
    text.forEachIndexed { i, c ->
        append(c)
        if ((c == '-' || c == '/') && i > 0 && i < text.lastIndex && text[i - 1].isLetter() && text[i + 1].isLetter()) {
            append(ZERO_WIDTH_SPACE)
        }
    }
}

internal const val ZERO_WIDTH_SPACE = '​'
private const val LONG_WORD = 12
