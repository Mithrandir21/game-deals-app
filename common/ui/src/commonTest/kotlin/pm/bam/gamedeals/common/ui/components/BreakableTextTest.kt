package pm.bam.gamedeals.common.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class BreakableTextTest {

    @Test
    fun long_joined_up_words_get_break_points_between_their_parts() {
        assertEquals(
            "Connect your Is\u200BThere\u200BAny\u200BDeal account",
            softBreakLongWords("Connect your IsThereAnyDeal account"),
        )
    }

    @Test
    fun short_words_and_plain_long_words_are_left_alone() {
        assertEquals("Connect your GOG account", softBreakLongWords("Connect your GOG account"))
        assertEquals("Internationalization", softBreakLongWords("Internationalization"))
        // Twelve letters or more get break points; eleven don't.
        assertEquals("Green\u200BMan\u200BGames", softBreakLongWords("GreenManGames"))
        assertEquals("GreenManGam", softBreakLongWords("GreenManGam"))
    }

    // A long name that fits a line of its own stays whole: "IsThereAny" / "Deal" splits only when it must.
    @Test
    fun a_long_word_that_fits_a_line_stays_whole() {
        assertEquals("Connect your IsThereAnyDeal account", softBreakLongWords("Connect your IsThereAnyDeal account") { false })
        assertEquals(
            "Connect your Is\u200BThere\u200BAny\u200BDeal account",
            softBreakLongWords("Connect your IsThereAnyDeal account") { it == "IsThereAnyDeal" },
        )
    }
}
