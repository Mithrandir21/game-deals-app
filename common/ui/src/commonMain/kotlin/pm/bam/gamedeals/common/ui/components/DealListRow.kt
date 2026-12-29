package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.devices.DeviceChip
import pm.bam.gamedeals.common.ui.devices.DeviceChipRow
import pm.bam.gamedeals.common.ui.devices.deviceChipsContentSuffix
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import pm.bam.gamedeals.common.ui.generated.resources.videogame_thumb

/**
 * The ITAD-style deal list row (UI Improvements board, Phase B): a wide thumbnail, the title and
 * [StoreLabel] stacked on the left, and the [DiscountBadge] + [PriceBlock] on the right. It replaces
 * the three near-duplicate rows — `HomeDealRow`, `DealRow`, and `RankedGameRow` — so it deliberately
 * takes **discrete, mostly-optional fields** rather than a `Deal`: ranked games carry only a
 * (nullable) boxart, title, and price, so they simply omit the store/discount/regular-price.
 *
 * Hidden when absent: the store line (no [storeName]), the discount badge ([discountPercent] <= 0,
 * handled by [DiscountBadge]), the regular-price strike-through (handled by [PriceBlock]), the
 * whole price block ([salePrice] null), and each ITAD flag badge ([hasVoucher] / [isNewHistoricalLow]
 * / [isLowestEver] / [isStoreLow] false). The voucher, discount and the one low-price letter sit together
 * in a [DealBadgeCluster] above the price.
 *
 * The interactive waitlist heart was retired (toggling now lives in the `GamePeekSheet`); instead the
 * row shows small **passive** [GameStateBadges] over the thumbnail corner when the game is
 * [isWaitlisted] and/or [isCollected], so state is still visible at a glance.
 *
 * An optional [supportingText] (e.g. the Winter Sale guide's "From Fallout · Activates on Steam") sits under the
 * store line in a muted style; it is part of the row's visible text, so callers include it in [contentDescription].
 *
 * When there is no [salePrice] but a [neutralChip] is given (e.g. an unreleased "New release" with no
 * deal yet), the chip stands in for the price column so every content row keeps the same anatomy.
 *
 * Accessibility mirrors [DealHeroTile]: the thumbnail + text + price form a single clickable node
 * carrying the caller's [contentDescription], extended with the badge suffixes ([gameStateContentSuffix]).
 *
 * Large text and zoom: when the title would get room for fewer than about a dozen characters a line, the row
 * stacks. A smaller picture sits beside the text, the title gets the full text width, and the price and badges sit
 * under it. The review line drops, and on the tightest rows the store's name drops too (its icon stays, at the
 * badges' height on their line). Stacked rows get more space above and below. Chosen in the large-text reviews on
 * 2026-12-03 and 2026-12-04.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DealListRow(
    title: String,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    imageUrl: String? = null,
    salePrice: String? = null,
    regularPrice: String? = null,
    neutralChip: String? = null,
    discountPercent: Int = 0,
    hasVoucher: Boolean = false,
    isNewHistoricalLow: Boolean = false,
    isStoreLow: Boolean = false,
    isLowestEver: Boolean = false,
    storeName: String? = null,
    storeIconUrl: String? = null,
    isWaitlisted: Boolean = false,
    isCollected: Boolean = false,
    supportingText: String? = null,
    isRare: Boolean = false,
    /** The crowd's review, e.g. "97% positive" (from the Worker's per-game signals); shown under the store. */
    reviewText: String? = null,
    /** The user's devices the game works on, by Valve's ratings (see `deviceChips`); shown under the review. */
    deviceChips: List<DeviceChip> = emptyList(),
) {
    // The flag badges (new-low / store-low / voucher) are visual-only on this merged node, so append
    // their spoken equivalents to the row's content description, keeping each badge and its TalkBack
    // announcement in lock-step. Mirrored in DealHeroTile.
    val rowContentDescription = contentDescription + dealBadgeContentSuffix(
        isNewHistoricalLow = isNewHistoricalLow,
        isLowestEver = isLowestEver,
        isStoreLow = isStoreLow,
        hasVoucher = hasVoucher,
        isRare = isRare,
    ) + gameStateContentSuffix(isWaitlisted = isWaitlisted, isCollected = isCollected) +
        (reviewText?.let { ", $it" } ?: "") + deviceChipsContentSuffix(deviceChips)
    BoxWithConstraints(modifier = modifier.fillMaxWidth().padding(horizontal = GameDealsCustomTheme.spacing.medium)) {
        // Large text and zoom: the title needs room for about a dozen characters a line beside the picture and the
        // price column. When it doesn't have that, the row stacks.
        val spacing = GameDealsCustomTheme.spacing
        val titleRoom = rememberTextWidth(TITLE_SAMPLE, MaterialTheme.typography.bodyMedium)
        val priceRoom = rememberTextWidth(PRICE_SAMPLE, MaterialTheme.typography.titleSmall)
        val besideRoom = maxWidth - spacing.rowThumbnailWidth - priceRoom - spacing.small * 2
        val stacked = besideRoom < titleRoom * STACK_AT
        val clickModifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button) { onClick() }
            // Stacked rows are tall and dense, so they get more room above and below to keep games apart.
            .padding(vertical = if (stacked) spacing.medium + spacing.small else spacing.small)
            .semantics(mergeDescendants = true) { this.contentDescription = rowContentDescription }

        val picture: @Composable (Modifier) -> Unit = { pictureModifier ->
            Box {
                AsyncImage(
                    model = imageUrl,
                    contentDescription = null, // the row's contentDescription carries the spoken text
                    contentScale = ContentScale.Crop,
                    error = painterResource(CommonRes.drawable.videogame_thumb),
                    modifier = pictureModifier.clip(MaterialTheme.shapes.small),
                )
                // Passive waitlist/collection status over the boxart corner (no interactive heart).
                GameStateBadges(
                    isWaitlisted = isWaitlisted,
                    isCollected = isCollected,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(spacing.extraSmall),
                )
            }
        }
        val badges: @Composable () -> Unit = {
            // ITAD-style badge cluster: [voucher] [-XX%] [N|H|S]. Draws nothing on ranked rows
            // (no discount or flags) so they keep a clean price-only column.
            DealBadgeCluster(
                discountPercent = discountPercent,
                hasVoucher = hasVoucher,
                isNewHistoricalLow = isNewHistoricalLow,
                isLowestEver = isLowestEver,
                isStoreLow = isStoreLow,
                isRare = isRare,
            )
        }
        val price: @Composable (Alignment.Horizontal) -> Unit = { alignment ->
            if (salePrice != null) {
                PriceBlock(
                    salePrice = salePrice,
                    regularPrice = regularPrice,
                    salePriceStyle = MaterialTheme.typography.titleSmall,
                    horizontalAlignment = alignment,
                )
            } else if (neutralChip != null) {
                // No deal to show (e.g. an unreleased release): a neutral chip keeps the price column's anatomy.
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                ) {
                    Text(
                        text = neutralChip,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = spacing.small, vertical = spacing.extraSmall),
                    )
                }
            }
        }

        if (!stacked) {
            Row(
                modifier = clickModifier,
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.small),
            ) {
                picture(Modifier.width(spacing.rowThumbnailWidth).height(spacing.rowThumbnailHeight))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                ) {
                    Text(text = title, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (storeName != null) StoreLabel(storeName = storeName, iconUrl = storeIconUrl)
                    if (reviewText != null) {
                        Text(
                            text = reviewText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    DeviceChipRow(deviceChips)
                    if (supportingText != null) SupportingText(supportingText)
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                ) {
                    badges()
                    price(Alignment.End)
                }
            }
        } else {
            // Stacked: the title gets the full text width, the badges and price sit on lines under it, and details
            // drop in a fixed order (the review line first, then the store's name; its icon stays, beside the badges).
            // The row's spoken description is unchanged.
            val smallPictureWidth = spacing.rowThumbnailWidth * SMALL_PICTURE
            val textWidth = maxWidth - smallPictureWidth - spacing.small
            val showStoreName = textWidth >= titleRoom * STORE_NAME_AT
            // Without its name, the store's icon is as tall as the pills and sits on their line.
            val pillHeight = with(LocalDensity.current) { MaterialTheme.typography.labelMedium.lineHeight.toDp() } +
                spacing.extraSmall * 2
            val details: @Composable () -> Unit = {
                Text(text = title, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(spacing.small),
                    verticalArrangement = Arrangement.spacedBy(spacing.extraSmall),
                    itemVerticalAlignment = Alignment.CenterVertically,
                ) {
                    price(Alignment.Start)
                    badges()
                    if (storeName != null && !showStoreName) {
                        StoreIcon(storeName = storeName, iconUrl = storeIconUrl, iconSize = pillHeight, contentDescription = null)
                    }
                }
                if (storeName != null && showStoreName) StoreLabel(storeName = storeName, iconUrl = storeIconUrl)
                DeviceChipRow(deviceChips)
                if (supportingText != null) SupportingText(supportingText)
            }
            // A small picture beside the text (chosen in the large-text review over a full-width picture above it).
            Row(modifier = clickModifier, horizontalArrangement = Arrangement.spacedBy(spacing.small)) {
                picture(Modifier.width(smallPictureWidth).height(spacing.rowThumbnailHeight * SMALL_PICTURE))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(spacing.extraSmall)) {
                    details()
                }
            }
        }
    }
}

/** Shown whole: cut at two lines, it lost the end of "Offer ends 3 Jan 2027, 18:00", at normal text size too. */
@Composable
private fun SupportingText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** A typical game title; the row stacks when its title has less than [STACK_AT] of this title's width. */
private const val TITLE_SAMPLE = "Red Dead Redemption"
private const val PRICE_SAMPLE = "$59.99"
private const val STACK_AT = 0.8f

/** A stacked row shows the store's name only while its text has at least this share of [TITLE_SAMPLE]'s width. */
private const val STORE_NAME_AT = 0.9f

/** The stacked row's small picture, as a share of the normal one. */
private const val SMALL_PICTURE = 0.6f

@Preview
@Composable
private fun DealListRow_Preview() {
    GameDealsTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(vertical = GameDealsCustomTheme.spacing.small)) {
                // Deal-style row: voucher + discount + new-low badge, struck regular price, waitlisted badge.
                DealListRow(
                    title = "No Man's Sky",
                    contentDescription = "No Man's Sky, on sale for 18,86 €, was 58,99 €, at eTail.Market",
                    onClick = {},
                    imageUrl = "https://example.com/nms.jpg",
                    salePrice = "18,86 €",
                    regularPrice = "58,99 €",
                    discountPercent = 68,
                    hasVoucher = true,
                    isNewHistoricalLow = true,
                    storeName = "eTail.Market",
                    isWaitlisted = true,
                )
                // Store-low badge ("S").
                DealListRow(
                    title = "Resident Evil 2",
                    contentDescription = "Resident Evil 2, on sale for 6,88 €, was 39,99 €, at GreenManGaming",
                    onClick = {},
                    imageUrl = "https://example.com/re2.jpg",
                    salePrice = "6,88 €",
                    regularPrice = "39,99 €",
                    discountPercent = 83,
                    isStoreLow = true,
                    storeName = "GreenManGaming",
                )
                // Ranked-style row: boxart, title, price only (no badges).
                DealListRow(
                    title = "Hollow Knight",
                    contentDescription = "Hollow Knight, 7,49 €",
                    onClick = {},
                    imageUrl = "https://example.com/hk.jpg",
                    salePrice = "7,49 €",
                )
            }
        }
    }
}

@Preview
@Composable
private fun DealListRow_Dark_Preview() {
    GameDealsTheme(darkTheme = true) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(vertical = GameDealsCustomTheme.spacing.small)) {
                DealListRow(
                    title = "Monster Hunter Wilds",
                    contentDescription = "Monster Hunter Wilds, on sale for 26,46 €, was 69,99 €, at GamersGate",
                    onClick = {},
                    imageUrl = "https://example.com/mhw.jpg",
                    salePrice = "26,46 €",
                    regularPrice = "69,99 €",
                    discountPercent = 62,
                    hasVoucher = true,
                    isNewHistoricalLow = true,
                    storeName = "GamersGate",
                    isWaitlisted = true,
                    isCollected = true,
                )
            }
        }
    }
}
