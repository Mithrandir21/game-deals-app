package pm.bam.gamedeals.testing.largetext

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteractionsProvider
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Large text and zoom: the hardest setting the app is designed for. 200% text on a 360 dp phone at its largest
 * display zoom leaves about 277 dp of width. Tests use a linear font scale, which is a little harsher than Android's
 * nonlinear scaling.
 */
const val LARGE_TEXT_FONT_SCALE = 2f
val LARGE_TEXT_WIDTH = 277.dp

/**
 * Fails when any text on screen is squeezed: a line break inside a word ("Waitli-sted", "$131. / 17"), text clipped
 * at its edge or after its last line, text running past the edge of the card or row that holds it, or text measured to nothing. Ellipsized lines are allowed (they're a deliberate cut). A break right
 * after a hyphen, a slash, a dash or an invisible break point counts as between words.
 */
fun SemanticsNodeInteractionsProvider.assertTextFits() {
    val nodes = onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
    check(nodes.isNotEmpty()) { "No text on screen" }
    val problems = nodes.flatMap { node -> node.textProblems() }
    check(problems.isEmpty()) { "Text doesn't fit:\n" + problems.joinToString("\n") }
}

/**
 * Fails when the text [text] is shown cut short with "…" (for labels that must be read whole, such as tab names). Checks
 * the first one on screen, or the first one inside an element matching [within].
 */
fun SemanticsNodeInteractionsProvider.assertNotShortened(text: String, within: SemanticsMatcher? = null) {
    // By its text, or by its description where long names got break points (BreakableText).
    val shown = hasText(text) or hasContentDescription(text)
    val node = onAllNodes(if (within == null) shown else shown and hasAnyAncestor(within), useUnmergedTree = true)
        .fetchSemanticsNodes().firstOrNull() ?: error("No text \"$text\" on screen")
    val layouts = mutableListOf<TextLayoutResult>()
    node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
    val layout = layouts.firstOrNull() ?: error("\"$text\" has no text layout")
    check((0 until layout.lineCount).none { layout.isLineEllipsized(it) }) { "\"$text\" is cut short with …" }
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
        // Edge to edge, which leaves out the space a wrapped line ends on. Except in an unbounded layout (scrolling
        // tabs): text there is centred about a billion pixels in, where its edges round to the nearest 64 to 128 px,
        // which made a whole "Community" tab look 448 px wide in its 357 px box on 2.625-density phones (Test Lab,
        // December 2026). There, the measured width; lines only break at newlines there, so no wrap space trails.
        val lineWidth = if (layout.multiParagraph.width > UNBOUNDED_LAYOUT_PX) layout.multiParagraph.getLineWidth(line)
            else layout.getLineRight(line) - layout.getLineLeft(line)
        if (lineWidth > layout.size.width + 1f) {
            problems += "\"$text\" is cut at its edge (line ${lineWidth.roundToInt()} px in a ${layout.size.width} px box)"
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
    // Past its line limit without a "…": the rest is just missing, so a badge read "-8" for "-80%" (iPhone, December 2026).
    val shownTo = layout.getLineEnd(lastLine)
    if (!layout.isLineEllipsized(lastLine) && text.substring(shownTo.coerceIn(0, text.length)).isNotBlank()) {
        problems += "\"$text\" shows only \"${text.substring(0, shownTo)}\""
    }
    outsideItsContainer()?.let { problems += "\"$text\" runs past the edge of what holds it ($it)" }
    return problems
}

/**
 * Text wider than an element that holds it, so that element cuts it off (a badge running off a card's edge). Checks
 * each holder up to the nearest scrolling one, which may hold more than it shows. Null when the text is inside.
 */
private fun SemanticsNode.outsideItsContainer(): String? {
    val left = positionInRoot.x
    val right = left + size.width
    var holder = parent
    while (holder != null && !holder.scrolls()) {
        val holderLeft = holder.positionInRoot.x
        val holderRight = holderLeft + holder.size.width
        if (holder.size.width > 0 && (left < holderLeft - 1f || right > holderRight + 1f)) {
            return "${(maxOf(holderLeft - left, right - holderRight)).roundToInt()} px over"
        }
        holder = holder.parent
    }
    return null
}

private fun SemanticsNode.scrolls(): Boolean =
    SemanticsProperties.HorizontalScrollAxisRange in config ||
        SemanticsProperties.VerticalScrollAxisRange in config ||
        SemanticsActions.ScrollBy in config

/** Wider than any screen: a layout this wide was given unbounded width. */
private const val UNBOUNDED_LAYOUT_PX = 1_000_000f

/** Characters a line may end on inside a word: hyphens, slashes, dashes and the invisible break point (U+200B). */
private const val BREAKABLE = "-/–—\u200B"
