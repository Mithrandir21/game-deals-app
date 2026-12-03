package pm.bam.gamedeals.common.ui.home

import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme

/**
 * Reusable composables for the curated Home feed (epic #219, Phase 5.3). The deal hero tile and
 * ranked-game row moved to `:common:ui/components` as `DealHeroTile` / `DealListRow` during the
 * ITAD-style UI Improvements work (board project #3); this file now hosts the account [StatCard].
 */

/**
 * A compact metric card (e.g. "Waitlisted: 12") for the account stats strip — shown on both Home and
 * the Account hub. When [onClick] is provided the whole card is a button (e.g. tapping "Waitlisted"
 * opens the Waitlist list).
 *
 * The optional [icon] sits to the left of the value/label so the card visually echoes the icon that
 * represents that same list elsewhere in the app (the bookmark for the waitlist, the library-check
 * for the collection — the same icons used on the peek sheet and the passive row badges), making the
 * association obvious. It is decorative: the merged node already speaks "$value $label".
 */
@Composable
fun StatCard(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    /** Large text: the icon sits above the number instead of beside it (see [StatCardRow]). */
    iconAbove: Boolean = false,
) {
    val cardModifier = modifier
        .let { if (onClick != null) it.clickable(role = Role.Button, onClick = onClick) else it }
        .semantics(mergeDescendants = true) { contentDescription = "$value $label" }
    Card(modifier = cardModifier) {
        val iconView: @Composable () -> Unit = {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null, // decorative; the merged node carries the spoken text
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(if (iconAbove) STAT_ICON_ABOVE else GameDealsCustomTheme.spacing.rowThumbnailHeight),
                )
            }
        }
        val texts: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                Text(text = value, style = MaterialTheme.typography.headlineMedium)
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (iconAbove) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(GameDealsCustomTheme.spacing.medium),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
            ) {
                iconView()
                texts()
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(GameDealsCustomTheme.spacing.medium),
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                iconView()
                texts()
            }
        }
    }
}

/**
 * [StatCard]s side by side, with large text falling back in steps so no label breaks mid-word: first the icon moves
 * above the number, then each card takes a full-width line of its own. [content] emits the cards with the given
 * modifier and icon placement.
 */
@Composable
fun StatCardRow(
    labels: List<String>,
    modifier: Modifier = Modifier,
    content: @Composable (cardModifier: Modifier, iconAbove: Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = modifier) {
        val spacing = GameDealsCustomTheme.spacing
        val count = labels.size.coerceAtLeast(1)
        val cardWidth = (maxWidth - spacing.medium * (count - 1)) / count
        val textRoom = maxOf(
            labels.maxOfOrNull { rememberTextWidth(it, MaterialTheme.typography.labelMedium) } ?: 0.dp,
            rememberTextWidth(STAT_VALUE_SAMPLE, MaterialTheme.typography.headlineMedium),
        ) + spacing.medium * 2
        when {
            cardWidth >= textRoom + spacing.rowThumbnailHeight + spacing.medium -> Row(horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
                content(Modifier.weight(1f), false)
            }
            cardWidth >= textRoom -> Row(horizontalArrangement = Arrangement.spacedBy(spacing.medium)) {
                content(Modifier.weight(1f), true)
            }
            else -> Column(verticalArrangement = Arrangement.spacedBy(spacing.medium)) {
                content(Modifier.fillMaxWidth(), false)
            }
        }
    }
}

private val STAT_ICON_ABOVE = 32.dp
private const val STAT_VALUE_SAMPLE = "999"
