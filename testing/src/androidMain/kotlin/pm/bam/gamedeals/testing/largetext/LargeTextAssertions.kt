package pm.bam.gamedeals.testing.largetext

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp

/**
 * Large text and zoom: the hardest setting the app is designed for. 200% text on a 360 dp phone at its largest
 * display zoom leaves about 277 dp of width. Tests use a linear font scale, which is a little harsher than Android's
 * nonlinear scaling.
 */
const val LARGE_TEXT_FONT_SCALE = 2f
val LARGE_TEXT_WIDTH = 277.dp

/**
 * Fails when any text on screen is squeezed: a line break inside a word ("Waitli-sted", "$131. / 17"), text clipped
 * at its edge, or text measured to nothing. Ellipsized lines are allowed (they're a deliberate cut). A break right
 * after a hyphen, a slash, a dash or an invisible break point counts as between words.
 */
fun SemanticsNodeInteractionsProvider.assertTextFits() {
    val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
    check(nodes.isNotEmpty()) { "No text on screen" }
    val problems = nodes.flatMap { node -> node.textProblems() }
    check(problems.isEmpty()) { "Text doesn't fit:\n" + problems.joinToString("\n") }
}

private fun SemanticsNode.textProblems(): List<String> {
    val layouts = mutableListOf<TextLayoutResult>()
    config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    val layout = layouts.firstOrNull() ?: return emptyList()
    val text = layout.layoutInput.text.text
    if (text.isBlank()) return emptyList()
    val problems = mutableListOf<String>()
    // Zero height is text that's hidden on purpose (a collapsed bar); zero width with height is text squeezed away.
    if (size.height == 0) return emptyList()
    if (size.width == 0) problems += "\"$text\" is squeezed to nothing"
    val lastLine = layout.lineCount - 1
    // A line drawn past the text's own width is clipped (e.g. a price set not to wrap).
    for (line in 0..lastLine) {
        if (layout.isLineEllipsized(line)) continue
        // The line's own width (text laid out with unbounded width, as in scrolling tabs, has huge edge offsets).
        if (layout.getLineRight(line) - layout.getLineLeft(line) > layout.size.width + 1f) {
            problems += "\"$text\" is cut at its edge"
            break
        }
    }
    for (line in 0 until lastLine) {
        if (layout.isLineEllipsized(line)) continue
        val end = layout.getLineEnd(line)
        if (end <= 0 || end >= text.length) continue
        val before = text[end - 1]
        val after = text[end]
        if (!before.isWhitespace() && !after.isWhitespace() && before !in BREAKABLE) {
            problems += "\"$text\" breaks inside a word: \"${text.substring(0, end)}\" / \"${text.substring(end)}\""
        }
    }
    return problems
}

/** Characters a line may end on inside a word: hyphens, slashes, dashes and the invisible break point (U+200B). */
private const val BREAKABLE = "-/–—\u200B"
