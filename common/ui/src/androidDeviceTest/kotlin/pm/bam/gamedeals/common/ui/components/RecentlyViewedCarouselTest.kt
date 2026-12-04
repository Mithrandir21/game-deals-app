package pm.bam.gamedeals.common.ui.components

import org.junit.Assert.assertTrue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import kotlinx.collections.immutable.persistentListOf
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.RecentlyViewedGame
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.assertTextFits

/**
 * Device UI coverage for [RecentlyViewedCarousel]. The carousel takes hoisted state + lambda callbacks,
 * so it's driven directly with fixture [RecentlyViewedGame]s (no ViewModel/Koin). Each tile is matched by
 * its accessibility content description — the title `Text` clears its own semantics, so it isn't matchable
 * by text.
 *
 * The height assertion guards a layout regression: the tile title is capped at two lines, and without a
 * matching floor a short title produced a shorter tile. Since the `LazyRow` is unconstrained, its height is
 * the max of the composed tiles, so that max changed as tiles scrolled in and out and the whole Home feed
 * below the carousel shifted.
 */
class RecentlyViewedCarouselTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun setContent(games: List<RecentlyViewedGame>, largeText: Boolean = false) {
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(if (largeText) LARGE_TEXT_FONT_SCALE else 1f) {
                    Box(if (largeText) Modifier.width(LARGE_TEXT_WIDTH) else Modifier) {
                        RecentlyViewedCarousel(
                            games = persistentListOf(*games.toTypedArray()),
                            onOpen = {},
                            onRemove = {},
                            onClearAll = {},
                        )
                    }
                }
            }
        }
    }

    // Large text and zoom: "Clear" moved under the title instead of breaking into "Clea" and "r".
    @Test
    fun at200PercentTextOnTheNarrowestWidthEveryWordFits() {
        setContent(MIXED_TITLE_GAMES, largeText = true)

        composeTestRule.onNodeWithText("Clear").assertIsDisplayed()
        composeTestRule.assertTextFits()
    }

    // iPhone spot-check of 1.8.1: at large text the 110 dp tiles split caption words ("PRAGMA" / "TA", "Expeditio" /
    // "n"). The caption is hidden from screen readers (the tile reads the title), so the check measures each word
    // against the tiles' shared width instead.
    @Test
    fun at200PercentTextEveryCaptionWordFitsItsTile() {
        val games = listOf(
            RecentlyViewedGame(gameId = "1", title = "Clair Obscur: Expedition 33", boxart = null),
            RecentlyViewedGame(gameId = "2", title = "PRAGMATA", boxart = null),
            RecentlyViewedGame(gameId = "3", title = "Antiquities", boxart = null),
        )
        lateinit var measurer: TextMeasurer
        lateinit var captionStyle: TextStyle
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                    measurer = rememberTextMeasurer()
                    captionStyle = MaterialTheme.typography.bodySmall
                    Box(Modifier.width(LARGE_TEXT_WIDTH)) {
                        RecentlyViewedCarousel(games = persistentListOf(*games.toTypedArray()), onOpen = {}, onRemove = {}, onClearAll = {})
                    }
                }
            }
        }

        val tileWidth = composeTestRule.onNodeWithContentDescription(games.first().title, substring = true).fetchSemanticsNode().size.width
        games.flatMap { it.title.split(' ') }.forEach { word ->
            val wordWidth = measurer.measure(word, captionStyle, maxLines = 1, softWrap = false).size.width
            assertTrue("\"$word\" ($wordWidth px) doesn't fit a $tileWidth px tile", wordWidth <= tileWidth)
        }
    }

    @Test
    fun tilesKeepAConstantHeightAcrossTitleLengths() {
        setContent(MIXED_TITLE_GAMES)

        val heights = MIXED_TITLE_GAMES.map { game ->
            composeTestRule.onNodeWithContentDescription(game.title, substring = true)
                .fetchSemanticsNode().size.height
        }

        assertEquals(
            "Tile heights differ ($heights), so the LazyRow resizes as tiles scroll in and out.",
            1,
            heights.toSet().size,
        )
    }

    @Test
    fun rendersNothingWhenHistoryIsEmpty() {
        setContent(emptyList())

        composeTestRule.onNodeWithContentDescription(SHORT_TITLE, substring = true).assertDoesNotExist()
    }

    private companion object {
        const val SHORT_TITLE = "Hades"

        /**
         * A one-line title, a title long enough to wrap to two lines, then another one-line title. Only
         * three 110dp tiles fit on a phone and a `LazyRow` doesn't compose off-screen items, so the
         * fixture stops at what's actually measurable.
         */
        val MIXED_TITLE_GAMES = listOf(
            RecentlyViewedGame(gameId = "1", title = SHORT_TITLE, boxart = null),
            RecentlyViewedGame(gameId = "2", title = "The Elder Scrolls V: Skyrim Special Edition", boxart = null),
            RecentlyViewedGame(gameId = "3", title = "Doom", boxart = null),
        )
    }
}
