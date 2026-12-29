package pm.bam.gamedeals.feature.home.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import pm.bam.gamedeals.common.ui.theme.darkScheme
import pm.bam.gamedeals.common.ui.theme.lightScheme
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Every sale look keeps its text readable (WCAG AA, 4.5:1) in both themes: the card's text and its accent line on the
 * card, and the "For you" icon on its circle. Catches a colour tweak to a seasonal look that would make the card hard
 * to read. Neutral is checked against the app's own schemes, since it borrows their container roles.
 */
class SalePaletteContrastTest {

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun neutral(scheme: ColorScheme) = SalePalette(
        ice = scheme.tertiaryContainer, onIce = scheme.onTertiaryContainer,
        hero = scheme.secondaryContainer, onHero = scheme.onSecondaryContainer, heroAccent = scheme.onSecondaryContainer,
    )

    private val looks = mapOf(
        "winter light" to WINTER_LIGHT,
        "winter dark" to WINTER_DARK,
        "spring light" to SPRING_LIGHT,
        "spring dark" to SPRING_DARK,
        "neutral light" to neutral(lightScheme),
        "neutral dark" to neutral(darkScheme),
    )

    @Test
    fun every_sale_look_keeps_its_text_readable() {
        looks.forEach { (name, palette) ->
            listOf(
                "card text" to contrast(palette.onHero, palette.hero),
                "card accent" to contrast(palette.heroAccent, palette.hero),
                "For you icon" to contrast(palette.onIce, palette.ice),
            ).forEach { (part, ratio) -> assertTrue(ratio >= 4.5f, "$name $part is only $ratio:1") }
        }
    }
}
