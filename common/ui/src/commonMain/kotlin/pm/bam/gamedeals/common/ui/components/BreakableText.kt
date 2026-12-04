package pm.bam.gamedeals.common.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle

/**
 * Large text and zoom: [text] that may break inside a very long joined-up word (such as "IsThereAnyDeal") between its
 * parts ("IsThereAny" / "Deal") rather than at any letter, when a narrow line can't hold the whole word. Only what's
 * drawn changes; screen readers and tests get [text] exactly.
 */
@Composable
fun BreakableText(text: String, modifier: Modifier = Modifier, style: TextStyle = LocalTextStyle.current) {
    val shown = remember(text) { softBreakLongWords(text) }
    Text(text = shown, style = style, modifier = modifier.clearAndSetSemantics { this.text = AnnotatedString(text) })
}

/** Adds an invisible break point before each capital inside words of [LONG_WORD] letters or more. */
internal fun softBreakLongWords(text: String): String = text.split(' ').joinToString(" ") { word ->
    if (word.length < LONG_WORD) word
    else buildString {
        word.forEachIndexed { i, c ->
            if (i > 0 && c.isUpperCase() && word[i - 1].isLowerCase()) append(ZERO_WIDTH_SPACE)
            append(c)
        }
    }
}

internal const val ZERO_WIDTH_SPACE = '\u200B'
private const val LONG_WORD = 12
