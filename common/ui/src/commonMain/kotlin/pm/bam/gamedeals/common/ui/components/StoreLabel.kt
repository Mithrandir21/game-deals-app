package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import org.jetbrains.compose.ui.tooling.preview.Preview
import pm.bam.gamedeals.common.ui.layout.rememberLineHeight
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme

/**
 * A compact store identity chip — a small leading icon/dot plus the store name — for the
 * ITAD-style deal surfaces (UI Improvements board, Phase A). ITAD tags every deal with its
 * store; our rows showed nothing, though `Store.storeName` / `Store.iconUrl` are available.
 *
 * The leading mark is delegated to [StoreIcon]: a bundled brand logo for the common stores,
 * otherwise the remote [iconUrl] image, otherwise a neutral dot tinted with [color] — so rows stay
 * aligned and the label reads cleanly anywhere (including over a hero scrim, where callers pass
 * a light [color]).
 *
 * String-agnostic: callers may pass a localized [contentDescription]; otherwise the visible
 * store name carries the semantics.
 *
 * A name too long for its line ends in "…", or with [fitName] shrinks to fit ([FitText]); the label then stays as tall
 * as a name that didn't shrink, so what's under it lines up from card to card.
 */
@Composable
fun StoreLabel(
    storeName: String,
    modifier: Modifier = Modifier,
    iconUrl: String? = null,
    color: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    contentDescription: String? = null,
    fitName: Boolean = false,
) {
    val semanticsModifier = contentDescription?.let { cd ->
        Modifier.clearAndSetSemantics { this.contentDescription = cd }
    } ?: Modifier

    val nameStyle = MaterialTheme.typography.labelMedium
    val heightModifier = if (fitName) Modifier.heightIn(min = rememberLineHeight(nameStyle)) else Modifier

    Row(
        modifier = modifier.then(semanticsModifier).then(heightModifier),
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StoreIcon(
            storeName = storeName,
            iconUrl = iconUrl,
            color = color,
            contentDescription = null, // decorative; the name carries the spoken text
        )
        if (fitName) {
            FitText(text = storeName, style = nameStyle, color = color)
        } else {
            Text(
                text = storeName,
                style = nameStyle,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Preview
@Composable
private fun StoreLabel_Preview() {
    GameDealsTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(GameDealsCustomTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
            ) {
                StoreLabel(storeName = "GreenManGaming", iconUrl = "https://example.com/gmg.png")
                StoreLabel(storeName = "Steam") // no icon -> neutral dot
            }
        }
    }
}

@Preview
@Composable
private fun StoreLabel_Dark_Preview() {
    GameDealsTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(
                modifier = Modifier.padding(GameDealsCustomTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
            ) {
                StoreLabel(storeName = "GamesPlanet US")
                StoreLabel(
                    storeName = "Epic Game Store",
                    color = MaterialTheme.colorScheme.onSurface, // e.g. over a hero scrim
                )
            }
        }
    }
}
