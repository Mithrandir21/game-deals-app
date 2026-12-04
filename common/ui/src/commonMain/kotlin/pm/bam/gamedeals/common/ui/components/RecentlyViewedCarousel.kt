package pm.bam.gamedeals.common.ui.components

import pm.bam.gamedeals.common.ui.layout.rememberWidestTextWidth
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import pm.bam.gamedeals.common.ui.layout.scaledMaxLines
import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableList
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.domain.models.RecentlyViewedGame
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_clear
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_open_cd
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_remove_cancel
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_remove_cd
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_remove_confirm_action
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_remove_confirm_message
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_remove_confirm_title
import pm.bam.gamedeals.common.ui.generated.resources.recently_viewed_title
import pm.bam.gamedeals.common.ui.generated.resources.videogame_thumb

/**
 * The recently-viewed games carousel (#211) — a horizontal strip of cover tiles, shared by Home and the
 * Deals tab. Tapping a tile re-opens the game (via the peek sheet); long-pressing removes that one entry;
 * the header "Clear" wipes the whole history. Renders nothing when [games] is empty, so callers can place
 * it unconditionally.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun RecentlyViewedCarousel(
    games: ImmutableList<RecentlyViewedGame>,
    onOpen: (RecentlyViewedGame) -> Unit,
    onRemove: (RecentlyViewedGame) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (games.isEmpty()) return
    // Long-press a tile to stage a removal; confirm before actually dropping it.
    var pendingRemoval: RecentlyViewedGame? by remember { mutableStateOf(null) }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
    ) {
        // Large text: when the title and "Clear" don't fit on one line, "Clear" goes on the line under the title.
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = GameDealsCustomTheme.spacing.large),
            horizontalArrangement = Arrangement.SpaceBetween,
            itemVerticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(CommonRes.string.recently_viewed_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            TextButton(onClick = onClearAll) {
                Text(stringResource(CommonRes.string.recently_viewed_clear))
            }
        }
        // Large text: tiles widen until the longest word in their titles fits a line, so captions never split a word
        // ("PRAGMA" / "TA" on iPhone); at most most of the screen. Unchanged at normal size.
        val widestWord = rememberWidestTextWidth(
            remember(games) { games.flatMap { it.title.split(' ') }.distinct() },
            MaterialTheme.typography.bodySmall,
        )
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val tileWidth = maxOf(TILE_WIDTH, widestWord).coerceAtMost(maxWidth * MAX_TILE_SHARE)
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = GameDealsCustomTheme.spacing.large),
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
            ) {
                items(games, key = { it.gameId }) { game ->
                    RecentlyViewedTile(game = game, width = tileWidth, onOpen = { onOpen(game) }, onRemove = { pendingRemoval = game })
                }
            }
        }
    }

    pendingRemoval?.let { game ->
        AlertDialog(
            onDismissRequest = { pendingRemoval = null },
            title = { KeepAppTextScale { Text(stringResource(CommonRes.string.recently_viewed_remove_confirm_title)) }},
            text = { KeepAppTextScale { Text(stringResource(CommonRes.string.recently_viewed_remove_confirm_message, game.title)) }},
            confirmButton = { KeepAppTextScale {
                TextButton(onClick = { onRemove(game); pendingRemoval = null }) {
                    Text(stringResource(CommonRes.string.recently_viewed_remove_confirm_action))
                }
            }},
            dismissButton = { KeepAppTextScale {
                TextButton(onClick = { pendingRemoval = null }) {
                    Text(stringResource(CommonRes.string.recently_viewed_remove_cancel))
                }
            }},
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RecentlyViewedTile(game: RecentlyViewedGame, width: Dp, onOpen: () -> Unit, onRemove: () -> Unit) {
    val openCd = stringResource(CommonRes.string.recently_viewed_open_cd, game.title)
    val removeCd = stringResource(CommonRes.string.recently_viewed_remove_cd, game.title)
    Column(
        modifier = Modifier
            .width(width)
            // Tap opens the game; long-press removes this one entry from the history.
            .combinedClickable(
                role = Role.Button,
                onClickLabel = openCd,
                onLongClickLabel = removeCd,
                onClick = onOpen,
                onLongClick = onRemove,
            )
            .semantics { contentDescription = openCd },
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall),
    ) {
        AsyncImage(
            model = game.boxart,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            // No loading placeholder or background — the cover fades in over the transparent screen
            // background, matching the other Home tiles so loading is unobtrusive. The error/fallback
            // icon still shows for genuinely-missing covers.
            error = painterResource(CommonRes.drawable.videogame_thumb),
            fallback = painterResource(CommonRes.drawable.videogame_thumb),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(GAME_COVER_ASPECT_RATIO)
                .clip(RoundedCornerShape(GameDealsCustomTheme.spacing.small)),
        )
        Text(
            text = game.title,
            style = MaterialTheme.typography.bodySmall,
            // Always reserve the same lines so a short and a long title take the same vertical space —
            // otherwise the LazyRow's height changes as tiles scroll in and out. More lines with large text.
            minLines = scaledMaxLines(2),
            maxLines = scaledMaxLines(2),
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics { },
        )
    }
}

// Portrait cover ratio (matches typical boxart); width-driven so tiles line up in the row.
private const val GAME_COVER_ASPECT_RATIO = 3f / 4f

/** A tile's width at normal text size. */
private val TILE_WIDTH = 110.dp

/** The most of the screen's width a tile may take when large text widens it. */
private const val MAX_TILE_SHARE = 0.6f
