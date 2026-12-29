package pm.bam.gamedeals.feature.home.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AcUnit
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import pm.bam.gamedeals.domain.repositories.wintersale.SaleLook

/**
 * The sale area's own colours on top of the app theme: the sale card ([hero]) and the accent of the "For you" tile
 * ([ice]). Game items use the app's shared badges and prices, so no deal colours live here.
 *
 * Each sale's file picks a [SaleLook]. Winter and spring are fixed colours with no Material roles behind them, so light
 * and dark come from the surface's lightness, and each text colour keeps at least 4.5:1 against what it sits on (checked
 * in `SalePaletteContrastTest`). Neutral, for a look this version doesn't know, uses the theme's container roles, which
 * Material keeps readable.
 */
internal data class SalePalette(
    val ice: Color,
    val onIce: Color,
    val hero: Color,
    val onHero: Color,
    val heroAccent: Color,
)

@Composable
internal fun salePalette(look: SaleLook): SalePalette {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    return when (look) {
        SaleLook.Winter -> if (dark) WINTER_DARK else WINTER_LIGHT
        SaleLook.Spring -> if (dark) SPRING_DARK else SPRING_LIGHT
        SaleLook.Neutral -> MaterialTheme.colorScheme.let {
            SalePalette(
                ice = it.tertiaryContainer, onIce = it.onTertiaryContainer,
                hero = it.secondaryContainer, onHero = it.onSecondaryContainer, heroAccent = it.onSecondaryContainer,
            )
        }
    }
}

/** The small icon beside the card's "The … is on" line: a snowflake, a flower, or a price tag. */
internal fun saleIcon(look: SaleLook): ImageVector = when (look) {
    SaleLook.Winter -> Icons.Filled.AcUnit
    SaleLook.Spring -> Icons.Filled.LocalFlorist
    SaleLook.Neutral -> Icons.Filled.LocalOffer
}

internal val WINTER_LIGHT = SalePalette(
    ice = Color(0xFFCDEBFF), onIce = Color(0xFF06304D),
    hero = Color(0xFFDCEFFF), onHero = Color(0xFF0A2540), heroAccent = Color(0xFF0B5C8A),
)
internal val WINTER_DARK = SalePalette(
    ice = Color(0xFF8FD3FF), onIce = Color(0xFF0E1626),
    hero = Color(0xFF16365A), onHero = Color(0xFFEEF3FA), heroAccent = Color(0xFF8FD3FF),
)

/** Spring: a pale leaf-green card with blossom pink on the "For you" tile. */
internal val SPRING_LIGHT = SalePalette(
    ice = Color(0xFFFFE3EE), onIce = Color(0xFF5B1235),
    hero = Color(0xFFDFF3DF), onHero = Color(0xFF0C2E14), heroAccent = Color(0xFF1D6A2E),
)
internal val SPRING_DARK = SalePalette(
    ice = Color(0xFFF5B8CF), onIce = Color(0xFF2B0A19),
    hero = Color(0xFF1D4A2B), onHero = Color(0xFFECF7EE), heroAccent = Color(0xFFA6E3B0),
)
