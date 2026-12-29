package pm.bam.gamedeals.common.ui.deal

import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import pm.bam.gamedeals.common.ui.layout.rememberWidestTextWidth
import pm.bam.gamedeals.common.ui.components.BreakableText
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.persistentListOf
import org.koin.compose.koinInject
import pm.bam.gamedeals.common.ui.components.RareBadge
import pm.bam.gamedeals.common.ui.components.formatMonthYear
import pm.bam.gamedeals.common.ui.signals.rememberGameSignals
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.common.ui.devices.deviceChipsContentSuffix
import pm.bam.gamedeals.common.ui.devices.deviceChips
import pm.bam.gamedeals.common.ui.devices.DeviceChipRow
import pm.bam.gamedeals.domain.models.RareDiscount
import pm.bam.gamedeals.domain.models.rareDiscount
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_rare_title
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_rare_last_deep
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_rare_deepest
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_rare_since_release
import pm.bam.gamedeals.common.ui.components.AllTimeLowBadge
import pm.bam.gamedeals.common.ui.components.DealLowFlag
import pm.bam.gamedeals.common.ui.components.NewHistoricalLowBadge
import pm.bam.gamedeals.common.ui.components.StoreLowBadge
import pm.bam.gamedeals.common.ui.components.dealBadgeContentSuffix
import pm.bam.gamedeals.common.ui.components.dealLowFlag
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_all_time_body
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_all_time_title
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_new_body
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_new_title
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_store_body
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_low_store_title
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import pm.bam.gamedeals.common.ui.PreviewStore
import pm.bam.gamedeals.common.ui.a11y.politeLiveRegion
import pm.bam.gamedeals.common.ui.components.StoreIcon
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.GameDetails
import pm.bam.gamedeals.common.ui.generated.resources.Res
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_cheapest_ever_label
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_data_loading_error_msg
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_data_loading_error_retry
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_game_image
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_go_to_deal_label
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_loading_indicator
import pm.bam.gamedeals.common.ui.generated.resources.deal_details_view_game_page_label
import pm.bam.gamedeals.common.ui.generated.resources.deal_collection_add_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_collection_remove_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_add_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_remove_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_ignore_add_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_ignore_remove_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_share_label
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_more_actions
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_best_price_at_store
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_no_deals_label
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_other_stores_label
import pm.bam.gamedeals.common.ui.generated.resources.game_peek_store_row_description
import pm.bam.gamedeals.common.ui.generated.resources.videogame_thumb

/**
 * The game-centric peek sheet (row-consolidation work): one quick-peek surface opened from every
 * game/deal row across Home and Deals. Shows the game's best current price + the other stores, with
 * waitlist / ignore / share actions and a "View game page" button into the full unified Game Page.
 * Driven by [GamePeekController].
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GamePeekSheet(
    data: GamePeekSheetData?,
    isWaitlisted: Boolean = false,
    isCollected: Boolean = false,
    isIgnored: Boolean = false,
    onDismiss: () -> Unit,
    onShare: (data: GamePeekSheetData.Data) -> Unit,
    onToggleWaitlist: (gameId: String) -> Unit = {},
    onToggleCollection: (gameId: String) -> Unit = {},
    onToggleIgnore: (gameId: String) -> Unit = {},
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onViewGamePage: (data: GamePeekSheetData.Data) -> Unit,
    onRetry: () -> Unit,
    // The sheet is a separate window that covers the screen's own snackbar, so action feedback is shown in here too.
    snackbarHostState: SnackbarHostState? = null,
) {
    val modalBottomSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    if (data != null) {
        ModalBottomSheet(
            onDismissRequest = { onDismiss() },
            sheetState = modalBottomSheetState,
            dragHandle = { BottomSheetDefaults.DragHandle() },
        ) { KeepAppTextScale {
            Box {
                // Scrolls: with a large display size and text, the note and the other stores can be taller than the screen.
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    GamePeekContent(data, isWaitlisted, isCollected, isIgnored, onShare, onToggleWaitlist, onToggleCollection, onToggleIgnore, goToWeb, onViewGamePage, onRetry)
                }
                snackbarHostState?.let { SnackbarHost(hostState = it, modifier = Modifier.align(Alignment.BottomCenter)) }
            }
        }}
    }
}

/**
 * The peek's body (header + best-price/stores + actions), independent of the [ModalBottomSheet] chrome.
 * Public so wide/tablet layouts can host it directly as a list-detail *detail pane* (see Deals) rather
 * than in a bottom sheet.
 */
@Composable
fun GamePeekContent(
    data: GamePeekSheetData,
    isWaitlisted: Boolean,
    isCollected: Boolean,
    isIgnored: Boolean,
    onShare: (data: GamePeekSheetData.Data) -> Unit,
    onToggleWaitlist: (gameId: String) -> Unit,
    onToggleCollection: (gameId: String) -> Unit,
    onToggleIgnore: (gameId: String) -> Unit,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onViewGamePage: (data: GamePeekSheetData.Data) -> Unit,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .wrapContentHeight()
            .navigationBarsPadding(),
    ) {
        // Header: thumbnail + title + best-price subtitle, with waitlist / ignore / share actions.
        val asData = data as? GamePeekSheetData.Data
        val bestDeal = asData?.bestDeal
        val subtitle = when {
            bestDeal != null -> stringResource(Res.string.game_peek_best_price_at_store, bestDeal.deal.priceDenominated, bestDeal.store.storeName)
            asData?.upcoming == true -> stringResource(Res.string.game_peek_no_deals_label)
            else -> ""
        }
        // The game's signals: the Rare line in the body, and the same device marks its row shows under the header.
        val signalsId = asData?.gameId?.takeIf { it.isNotEmpty() }
        val signals = rememberGameSignals(listOfNotNull(signalsId))
        val deviceChips = signals.deviceChips(signalsId, bestDeal?.deal?.platforms ?: CopyPlatforms.Unknown)
        // Waitlist / ignore act on a real ITAD id; disabled for the "upcoming" state that never resolved one.
        val canAct = asData != null && data.gameId.isNotEmpty()
        BoxWithConstraints(
            modifier = Modifier.fillMaxWidth().padding(horizontal = GameDealsCustomTheme.spacing.medium, vertical = GameDealsCustomTheme.spacing.small),
        ) {
            // Large text and zoom: with too little room for the title between the picture and the buttons, the title
            // gets its own line and the picture and buttons share the line under it.
            val titleRoom = rememberTextWidth(TITLE_SAMPLE, MaterialTheme.typography.titleMedium)
            val stacked = maxWidth - PEEK_THUMB_WIDTH - PEEK_ACTIONS_WIDTH - GameDealsCustomTheme.spacing.medium * 2 < titleRoom * HEADER_STACK_AT
            val thumb: @Composable () -> Unit = {
                AsyncImage(
                    model = data.thumb,
                    contentDescription = stringResource(Res.string.deal_details_game_image, data.gameName),
                    contentScale = ContentScale.Crop,
                    error = painterResource(Res.drawable.videogame_thumb),
                    modifier = Modifier
                        .padding(GameDealsCustomTheme.spacing.small)
                        .width(80.dp)
                        .height(45.dp)
                        .clip(MaterialTheme.shapes.small),
                )
            }
            val titles: @Composable (Modifier) -> Unit = { titleModifier ->
                Column(modifier = titleModifier) {
                    Text(text = data.gameName, style = MaterialTheme.typography.titleMedium)
                    if (subtitle.isNotEmpty()) {
                        // Keeps the store's name whole: at normal size on iPhone it split as "Gree" / "nManGaming".
                        BreakableText(text = subtitle, style = MaterialTheme.typography.bodyMedium.copy(color = MaterialTheme.colorScheme.onSurfaceVariant))
                    }
                    if (deviceChips.isNotEmpty()) {
                        val spoken = deviceChipsContentSuffix(deviceChips).removePrefix(", ")
                        DeviceChipRow(
                            chips = deviceChips,
                            modifier = Modifier.padding(top = GameDealsCustomTheme.spacing.extraSmall).clearAndSetSemantics { contentDescription = spoken },
                        )
                    }
                }
            }
            val actions: @Composable () -> Unit = {
                // Waitlist (bookmark) + Collection (library-check) are the two primary, distinct actions;
                // the less-used Share + Ignore fold into an overflow menu so four icons don't crowd the title.
                IconButton(enabled = canAct, onClick = { onToggleWaitlist(data.gameId) }) {
                    AnimatedContent(targetState = isWaitlisted, label = "waitlist-icon") { waitlisted ->
                        Icon(
                            imageVector = if (waitlisted) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                            tint = if (waitlisted) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            contentDescription = stringResource(if (waitlisted) Res.string.deal_favourite_remove_action else Res.string.deal_favourite_add_action),
                        )
                    }
                }
                IconButton(enabled = canAct, onClick = { onToggleCollection(data.gameId) }) {
                    AnimatedContent(targetState = isCollected, label = "collection-icon") { collected ->
                        Icon(
                            imageVector = if (collected) Icons.Filled.LibraryAddCheck else Icons.Outlined.LibraryAddCheck,
                            tint = if (collected) MaterialTheme.colorScheme.primary else LocalContentColor.current,
                            contentDescription = stringResource(if (collected) Res.string.deal_collection_remove_action else Res.string.deal_collection_add_action),
                        )
                    }
                }
                Box {
                    var menuExpanded by remember { mutableStateOf(false) }
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(imageVector = Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.game_peek_more_actions))
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) { KeepAppTextScale {
                        DropdownMenuItem(
                            text = { Text(stringResource(Res.string.deal_share_label)) },
                            leadingIcon = { Icon(Icons.Filled.Share, contentDescription = null) },
                            enabled = bestDeal != null,
                            onClick = {
                                menuExpanded = false
                                asData?.let(onShare)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(if (isIgnored) Res.string.deal_ignore_remove_action else Res.string.deal_ignore_add_action)) },
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Filled.VisibilityOff,
                                    tint = if (isIgnored) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                    contentDescription = null,
                                )
                            },
                            enabled = canAct,
                            onClick = {
                                menuExpanded = false
                                onToggleIgnore(data.gameId)
                            },
                        )
                    }}
                }
            }
            if (stacked) {
                Column {
                    titles(Modifier.fillMaxWidth().padding(horizontal = GameDealsCustomTheme.spacing.small))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        thumb()
                        Spacer(Modifier.weight(1f))
                        actions()
                    }
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    thumb()
                    titles(Modifier.weight(1f).padding(horizontal = GameDealsCustomTheme.spacing.medium))
                    actions()
                }
            }
        }
        HorizontalDivider()
        when (data) {
            is GamePeekSheetData.Loading -> {
                val loadingCd = stringResource(Res.string.deal_details_loading_indicator)
                Box(modifier = Modifier.fillMaxWidth().padding(GameDealsCustomTheme.spacing.extraLarge)) {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(120.dp)
                            .wrapContentSize(Alignment.Center)
                            .align(Alignment.Center)
                            .semantics { contentDescription = loadingCd },
                    )
                }
            }

            is GamePeekSheetData.Data -> PeekBody(data, signals, goToWeb, onViewGamePage)
            is GamePeekSheetData.Error -> PeekError(onRetry)
        }
    }
}

/**
 * The low-price letters the sheet explains: the best deal's first, then any other store's, each once — so a
 * letter seen on a row or tile is spelled out here even when that store isn't the cheapest.
 */
internal fun peekLowFlags(best: GameDetails.GameDeal?, others: List<GameDetails.GameDeal>): List<DealLowFlag> =
    (listOfNotNull(best) + others)
        .mapNotNull { dealLowFlag(isNewHistoricalLow = it.isNewHistoricalLow, isLowestEver = it.isLowestEver, isStoreLow = it.isStoreLow) }
        .distinct()

@Composable
private fun LowPriceLetter(flag: DealLowFlag?) {
    when (flag) {
        DealLowFlag.NEW_LOW -> NewHistoricalLowBadge()
        DealLowFlag.ALL_TIME_LOW -> AllTimeLowBadge()
        DealLowFlag.STORE_LOW -> StoreLowBadge()
        null -> Unit
    }
}

/** "[N] New low: just hit its lowest price ever" — one line on a phone; wraps rather than cuts at large text sizes. */
@Composable
private fun LowPriceLine(flag: DealLowFlag) {
    val (title, body) = when (flag) {
        DealLowFlag.NEW_LOW -> Res.string.game_peek_low_new_title to Res.string.game_peek_low_new_body
        DealLowFlag.ALL_TIME_LOW -> Res.string.game_peek_low_all_time_title to Res.string.game_peek_low_all_time_body
        DealLowFlag.STORE_LOW -> Res.string.game_peek_low_store_title to Res.string.game_peek_low_store_body
    }
    val titleText = stringResource(title)
    val bodyText = stringResource(body)
    val spoken = "$titleText: $bodyText"
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        LowPriceLetter(flag)
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(titleText) }
                append(": ")
                append(bodyText)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

/** "[Rare] Rare discount: last this deep in Mar 2025" (or "the deepest in 2 years", or "since release"). */
@Composable
private fun RareLine(rare: RareDiscount) {
    val titleText = stringResource(Res.string.game_peek_rare_title)
    val bodyText = rare.lastThisDeepEpochMs?.let { stringResource(Res.string.game_peek_rare_last_deep, formatMonthYear(it)) }
        ?: stringResource(if (rare.sinceRelease) Res.string.game_peek_rare_since_release else Res.string.game_peek_rare_deepest)
    val spoken = "$titleText: $bodyText"
    Row(
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        RareBadge()
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(titleText) }
                append(": ")
                append(bodyText)
            },
            style = MaterialTheme.typography.bodyMedium,
        )
    }
}

@Composable
private fun PeekBody(
    data: GamePeekSheetData.Data,
    signals: Map<String, GameSignals>,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onViewGamePage: (data: GamePeekSheetData.Data) -> Unit,
) {
    // Records the click-through to a store before the in-app browser opens. This is the single peek sheet
    // shown from Home/Deals/Discover/Bundle, so one capture point covers all those deal opens.
    val analytics: Analytics = koinInject()
    fun recordDealOpen(pair: StoreDealPair) = analytics.capture(
        AnalyticsEvents.DEAL_STORE_OPENED,
        mapOf(
            "game_id" to data.gameId,
            "store_id" to pair.store.storeID,
            "store_name" to pair.store.storeName,
            "discount_pct" to pair.deal.savings,
        ),
    )
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
    val bodyWidth = maxWidth
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        val lowFlags = peekLowFlags(data.bestDeal?.deal, data.otherStores.map { it.deal })
        val rare = data.bestDeal?.let { best -> signals[data.gameId]?.rareDiscount(best.deal.savings) }
        if (lowFlags.isNotEmpty() || rare != null) {
            // One soft grey box holds the letters' explanations, so they read as a note about the prices below.
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, MaterialTheme.shapes.medium)
                    .padding(horizontal = GameDealsCustomTheme.spacing.large - GameDealsCustomTheme.spacing.small, vertical = GameDealsCustomTheme.spacing.medium + GameDealsCustomTheme.spacing.extraSmall),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
            ) {
                rare?.let { RareLine(it) }
                lowFlags.forEach { flag -> LowPriceLine(flag) }
            }
        }

        // Large text: store rows stack once the longest store name here wouldn't fit on one line beside its price
        // (a name squeezed beside the price split mid-word, "WinGameStor" / "e").
        val storeNameRoom = rememberWidestTextWidth(data.otherStores.map { it.store.storeName }, LocalTextStyle.current)
        val storePriceRoom = rememberWidestTextWidth(data.otherStores.map { it.deal.priceDenominated } + PRICE_SAMPLE, LocalTextStyle.current)
        val hasLetter = data.otherStores.any { dealLowFlag(it.deal.isNewHistoricalLow, it.deal.isLowestEver, it.deal.isStoreLow) != null }
        val letterRoom = if (hasLetter) {
            rememberTextWidth("N", MaterialTheme.typography.labelMedium) + GameDealsCustomTheme.spacing.small * 2 + GameDealsCustomTheme.spacing.medium
        } else {
            0.dp
        }
        val storesStacked = bodyWidth - GameDealsCustomTheme.spacing.large * 2 - 28.dp - storePriceRoom - letterRoom -
            GameDealsCustomTheme.spacing.medium * 2 < storeNameRoom
        if (data.otherStores.isNotEmpty()) {
            Text(text = stringResource(Res.string.game_peek_other_stores_label), style = MaterialTheme.typography.titleSmall)
            data.otherStores.forEach { pair ->
                // The row's own description replaces its text for TalkBack, so it also says the letter shown before the price.
                val rowCd = stringResource(Res.string.game_peek_store_row_description, pair.deal.priceDenominated, pair.store.storeName) +
                    dealBadgeContentSuffix(
                        isNewHistoricalLow = pair.deal.isNewHistoricalLow,
                        isLowestEver = pair.deal.isLowestEver,
                        isStoreLow = pair.deal.isStoreLow,
                        hasVoucher = false,
                    )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button) { recordDealOpen(pair); goToWeb(pair.deal.url, data.gameName) }
                        .padding(vertical = GameDealsCustomTheme.spacing.extraSmall)
                        .semantics(mergeDescendants = true) { contentDescription = rowCd },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
                ) {
                    StoreIcon(
                        storeName = pair.store.storeName,
                        iconUrl = pair.store.iconUrl,
                        iconSize = 28.dp,
                        color = LocalContentColor.current,
                        contentDescription = null,
                    )
                    if (storesStacked) {
                        // Large text: the name gets the full width, the letter and price go under it.
                        Column(modifier = Modifier.weight(1f)) {
                            BreakableText(text = pair.store.storeName)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium)) {
                                LowPriceLetter(dealLowFlag(pair.deal.isNewHistoricalLow, pair.deal.isLowestEver, pair.deal.isStoreLow))
                                Text(text = pair.deal.priceDenominated, maxLines = 1, softWrap = false)
                            }
                        }
                    } else {
                        Text(modifier = Modifier.weight(1f), text = pair.store.storeName)
                        LowPriceLetter(dealLowFlag(pair.deal.isNewHistoricalLow, pair.deal.isLowestEver, pair.deal.isStoreLow))
                        Text(text = pair.deal.priceDenominated)
                    }
                }
            }
        }

        data.cheapestPriceEver?.let {
            // ITAD's prices endpoint doesn't return the low's date (it's mapped to ""), so show just the
            // price rather than a dangling "… on ".
            Text(
                text = stringResource(Res.string.deal_details_cheapest_ever_label) + it.priceDenominated,
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        // Primary "Go to deal" + secondary "View game page" actions, side by side at the bottom of the sheet. With large
        // text, when either label wouldn't fit half the width, they stack full width with the primary on top.
        val viewLabel = stringResource(Res.string.deal_details_view_game_page_label)
        val goLabel = stringResource(Res.string.deal_details_go_to_deal_label)
        val labelRoom = maxOf(rememberTextWidth(viewLabel, MaterialTheme.typography.labelLarge), rememberTextWidth(goLabel, MaterialTheme.typography.labelLarge))
        val buttonsStacked = (bodyWidth - GameDealsCustomTheme.spacing.large * 2 - GameDealsCustomTheme.spacing.medium) / 2 < labelRoom + BUTTON_PADDING
        val viewButton: @Composable (Modifier) -> Unit = { buttonModifier ->
            OutlinedButton(modifier = buttonModifier, onClick = { onViewGamePage(data) }) { Text(text = viewLabel) }
        }
        val goButton: @Composable (Modifier) -> Unit = { buttonModifier ->
            data.bestDeal?.let { best ->
                Button(modifier = buttonModifier, onClick = { recordDealOpen(best); goToWeb(best.deal.url, data.gameName) }) { Text(text = goLabel) }
            }
        }
        if (buttonsStacked) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(top = GameDealsCustomTheme.spacing.small),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
            ) {
                goButton(Modifier.fillMaxWidth())
                viewButton(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = GameDealsCustomTheme.spacing.small),
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
            ) {
                viewButton(Modifier.weight(1f))
                goButton(Modifier.weight(1f))
            }
        }
    }
}
}

@Composable
private fun PeekError(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp)
            .padding(horizontal = GameDealsCustomTheme.spacing.medium)
            .wrapContentSize(Alignment.Center),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Announce the error when it replaces the loading spinner in the already-open sheet.
        Text(
            text = stringResource(Res.string.deal_details_data_loading_error_msg),
            modifier = Modifier.politeLiveRegion(),
        )
        Button(
            modifier = Modifier.padding(vertical = GameDealsCustomTheme.spacing.large),
            onClick = onRetry,
        ) {
            Text(text = stringResource(Res.string.deal_details_data_loading_error_retry))
        }
    }
}

private val previewDeal = GameDetails.GameDeal(
    storeID = PreviewStore.storeID,
    dealID = "preview-deal-1",
    priceValue = 18.86,
    priceDenominated = "18,86 €",
    retailPriceValue = 58.99,
    retailPriceDenominated = "58,99 €",
    savings = 68,
    url = "https://example.com/deal",
)

private val previewPeekData = GamePeekSheetData.Data(
    gameId = "123",
    gameName = "No Man's Sky",
    thumb = "https://example.com/nms.jpg",
    bestDeal = StoreDealPair(store = PreviewStore, deal = previewDeal),
    otherStores = persistentListOf(
        StoreDealPair(store = PreviewStore.copy(storeID = 7, storeName = "GOG"), deal = previewDeal.copy(dealID = "d2", priceDenominated = "21,99 €")),
    ),
    cheapestPriceEver = GameDetails.GameCheapestPriceEver(priceValue = 14.99, priceDenominated = "14,99 €", date = "2023-11-24"),
    upcoming = false,
)

@Preview
@Composable
private fun GamePeekSheet_Data_Preview() {
    GameDealsTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            GamePeekContent(previewPeekData, false, false, false, {}, {}, {}, {}, { _, _ -> }, {}, {})
        }
    }
}

@Preview
@Composable
private fun GamePeekSheet_Upcoming_Preview() {
    GameDealsTheme {
        Surface(color = MaterialTheme.colorScheme.surface) {
            GamePeekContent(
                previewPeekData.copy(bestDeal = null, otherStores = persistentListOf(), cheapestPriceEver = null, upcoming = true),
                false, false, false, {}, {}, {}, {}, { _, _ -> }, {}, {},
            )
        }
    }
}

private const val TITLE_SAMPLE = "Red Dead Redemption"
private const val PRICE_SAMPLE = "$59.99"
/** The header is already narrow at normal size (about ten characters a line), so it stacks only below half the sample. */
private const val HEADER_STACK_AT = 0.5f
private val PEEK_THUMB_WIDTH = 96.dp
private val PEEK_ACTIONS_WIDTH = 144.dp

/** A button's horizontal padding around its label (Material's buttons). */
private val BUTTON_PADDING = 48.dp
