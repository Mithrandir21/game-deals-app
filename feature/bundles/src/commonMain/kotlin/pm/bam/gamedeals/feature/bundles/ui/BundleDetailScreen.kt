package pm.bam.gamedeals.feature.bundles.ui

import pm.bam.gamedeals.common.ui.layout.scaledMaxLines
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableMap
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import pm.bam.gamedeals.common.ui.share.DealShareSheet
import pm.bam.gamedeals.common.ui.share.rememberDealSharer
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.common.ui.SingleEventEffect
import pm.bam.gamedeals.common.ui.a11y.politeLiveRegion
import pm.bam.gamedeals.common.ui.components.DealBadgeCluster
import pm.bam.gamedeals.common.ui.components.BreakableText
import pm.bam.gamedeals.common.ui.deal.GamePeekSheet
import pm.bam.gamedeals.common.ui.deal.GamePeekSheetData
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Bundle
import pm.bam.gamedeals.domain.models.BundleGamePrice
import pm.bam.gamedeals.domain.models.thumbnail
import pm.bam.gamedeals.feature.bundles.generated.resources.Res
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_expiry
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_game_image
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_get_bundle
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_historical_low
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_included_games
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_no_deal
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_price_at
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_published
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_tier
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_tier_price
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_bundle_price
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_current
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_low
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_partial
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_savings
import pm.bam.gamedeals.feature.bundles.generated.resources.bundle_detail_value_title
import pm.bam.gamedeals.feature.bundles.generated.resources.bundles_row_game_count
import pm.bam.gamedeals.feature.bundles.generated.resources.bundles_screen_data_loading_error_msg
import pm.bam.gamedeals.feature.bundles.generated.resources.bundles_screen_data_loading_error_retry
import pm.bam.gamedeals.feature.bundles.generated.resources.bundles_screen_loading_indicator
import pm.bam.gamedeals.feature.bundles.generated.resources.bundles_screen_navigation_back_button
import pm.bam.gamedeals.feature.bundles.ui.BundleDetailViewModel.BundleDetailScreenData
import pm.bam.gamedeals.feature.bundles.ui.BundleDetailViewModel.BundleValueSummary
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.generated.resources.library_action_failed
import pm.bam.gamedeals.common.navigation.SignInPromptController
import pm.bam.gamedeals.common.ui.generated.resources.videogame_thumb

@Composable
internal fun BundleDetailScreen(
    onBack: () -> Unit,
    goToWeb: (url: String, title: String) -> Unit,
    onGameClick: (gameId: String) -> Unit,
    viewModel: BundleDetailViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val gamePeek by viewModel.gamePeek.collectAsStateWithLifecycle()
    val waitlistIds by viewModel.waitlistIds.collectAsStateWithLifecycle()
    val collectionIds by viewModel.collectionIds.collectAsStateWithLifecycle()
    val ignoredIds by viewModel.ignoredIds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionFailed = stringResource(CommonRes.string.library_action_failed)

    BundleDetailScreenContent(
        state = state,
        gamePeek = gamePeek,
        waitlistIds = waitlistIds,
        collectionIds = collectionIds,
        ignoredIds = ignoredIds,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        goToWeb = goToWeb,
        onGameClick = onGameClick,
        onPeekGame = { gameId, gameName, thumb -> viewModel.peekGame(gameId, gameName, thumb) },
        onToggleWaitlist = { gameId -> viewModel.toggleWaitlist(gameId) },
        onToggleCollection = { gameId -> viewModel.toggleCollection(gameId) },
        onToggleIgnore = { gameId -> viewModel.toggleIgnore(gameId) },
        onDismissPeek = { viewModel.dismissPeek() },
        onShare = { peekData -> viewModel.onShareClicked(peekData) },
        onRetryPeek = {
            viewModel.gamePeek.value?.let { peek ->
                if (peek.gameId.isNotEmpty()) viewModel.peekGame(peek.gameId, peek.gameName, peek.thumb)
            }
        },
        onRetry = viewModel::load,
    )

    val dealSharer = rememberDealSharer()

    DealShareSheet(dealSharer)
    // Collect one-shot UI events and dispatch them (share sheet / sign-in snackbar).
    SingleEventEffect(viewModel.events) { event ->
        when (event) {
            is BundleDetailViewModel.BundleDetailUiEvent.ShareDeal -> dealSharer.share(event.share)
            BundleDetailViewModel.BundleDetailUiEvent.SignInRequired -> SignInPromptController.request()
            BundleDetailViewModel.BundleDetailUiEvent.ActionFailed -> snackbarHostState.showSnackbar(actionFailed)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BundleDetailScreenContent(
    state: BundleDetailScreenData,
    gamePeek: GamePeekSheetData?,
    waitlistIds: ImmutableSet<String>,
    collectionIds: ImmutableSet<String>,
    ignoredIds: ImmutableSet<String>,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    goToWeb: (url: String, title: String) -> Unit,
    onGameClick: (gameId: String) -> Unit,
    onPeekGame: (gameId: String, gameName: String, thumb: String?) -> Unit,
    onToggleWaitlist: (gameId: String) -> Unit,
    onToggleCollection: (gameId: String) -> Unit,
    onToggleIgnore: (gameId: String) -> Unit,
    onDismissPeek: () -> Unit,
    onShare: (data: GamePeekSheetData.Data) -> Unit,
    onRetryPeek: () -> Unit,
    onRetry: () -> Unit,
) {
    val title = (state as? BundleDetailScreenData.Data)?.bundle?.title.orEmpty()
    val peekGameId = gamePeek?.gameId?.takeIf { it.isNotEmpty() }
    Surface(color = MaterialTheme.colorScheme.background) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    title = {
                        Text(
                            modifier = Modifier.semantics { heading() },
                            text = title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.bundles_screen_navigation_back_button),
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding: PaddingValues ->
            Box(modifier = Modifier.fillMaxSize()) {
                when (state) {
                    BundleDetailScreenData.Loading -> {
                        val loadingCd = stringResource(Res.string.bundles_screen_loading_indicator)
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(innerPadding)
                                .fillMaxSize()
                                .wrapContentSize(Alignment.Center)
                                .semantics { contentDescription = loadingCd },
                        )
                    }

                    BundleDetailScreenData.Error -> Column(
                        modifier = Modifier
                            .padding(innerPadding)
                            .fillMaxSize()
                            .padding(GameDealsCustomTheme.spacing.large)
                            .wrapContentSize(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
                    ) {
                        Text(stringResource(Res.string.bundles_screen_data_loading_error_msg), modifier = Modifier.politeLiveRegion())
                        Button(onClick = onRetry) { Text(stringResource(Res.string.bundles_screen_data_loading_error_retry)) }
                    }

                    is BundleDetailScreenData.Data -> BundleDetailBody(
                        data = state,
                        goToWeb = goToWeb,
                        onPeekGame = onPeekGame,
                        modifier = Modifier.padding(innerPadding),
                    )
                }

                // The shared game-centric peek sheet — opened by tapping a bundle game row, same as Home/Deals.
                GamePeekSheet(
                    snackbarHostState = snackbarHostState,
                    data = gamePeek,
                    isWaitlisted = peekGameId?.let { it in waitlistIds } == true,
                    isCollected = peekGameId?.let { it in collectionIds } == true,
                    isIgnored = peekGameId?.let { it in ignoredIds } == true,
                    onDismiss = onDismissPeek,
                    onShare = onShare,
                    onToggleWaitlist = onToggleWaitlist,
                    onToggleCollection = onToggleCollection,
                    onToggleIgnore = onToggleIgnore,
                    goToWeb = goToWeb,
                    onViewGamePage = { peekData -> onGameClick(peekData.gameId) },
                    onRetry = onRetryPeek,
                )
            }
        }
    }
}

@Composable
private fun BundleDetailBody(
    data: BundleDetailScreenData.Data,
    goToWeb: (url: String, title: String) -> Unit,
    onPeekGame: (gameId: String, gameName: String, thumb: String?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val bundle = data.bundle
    // Records the click-through to the bundle's store. goToWeb is also used for in-bundle game peeks (those
    // are captured as deal_store_opened by the peek sheet), so capture only at the bundle's own button below.
    val analytics: Analytics = koinInject()
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(GameDealsCustomTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                Text(text = bundle.storeName, style = MaterialTheme.typography.titleMedium)
                Text(
                    text = stringResource(Res.string.bundles_row_game_count, bundle.gameCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            Button(
                onClick = {
                    analytics.capture(
                        AnalyticsEvents.BUNDLE_STORE_OPENED,
                        mapOf(
                            "bundle_id" to bundle.id,
                            "store_name" to bundle.storeName,
                            "game_count" to bundle.gameCount,
                        ),
                    )
                    goToWeb(bundle.url, bundle.title)
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.bundle_detail_get_bundle))
            }
        }

        bundle.expiryEpochMs?.let { expiry ->
            item { BundleCountdown(expiryEpochMs = expiry, modifier = Modifier.fillMaxWidth()) }
        }

        bundle.details?.let { details ->
            item {
                Text(
                    text = details,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Surfaced near the top so the savings are visible before scrolling through the tiers.
        data.valueSummary?.let { summary ->
            item { OverallValueCard(summary) }
        }

        if (bundle.tiers.isNotEmpty()) {
            bundle.tiers.forEachIndexed { index, tier ->
                item(key = "tier_$index") { TierHeader(tierNumber = index + 1, priceDenominated = tier.priceDenominated) }
                items(tier.games, key = { "tier_${index}_${it.id}" }) { game ->
                    BundleGameRow(game = game, price = data.prices[game.id], onClick = { onPeekGame(game.id, game.title, game.artwork.thumbnail) })
                }
            }
        } else if (bundle.games.isNotEmpty()) {
            item {
                Text(
                    modifier = Modifier.semantics { heading() },
                    text = stringResource(Res.string.bundle_detail_included_games),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            items(bundle.games, key = { it.id }) { game ->
                BundleGameRow(game = game, price = data.prices[game.id], onClick = { onPeekGame(game.id, game.title, game.artwork.thumbnail) })
            }
        }

        item { BundleFooter(bundle) }
    }
}

@Composable
private fun TierHeader(tierNumber: Int, priceDenominated: String?) {
    LabelValueRow(
        label = stringResource(Res.string.bundle_detail_tier, tierNumber),
        value = priceDenominated?.let { stringResource(Res.string.bundle_detail_tier_price, it) },
        style = MaterialTheme.typography.titleMedium,
        labelModifier = Modifier.semantics { heading() },
        modifier = Modifier.padding(top = GameDealsCustomTheme.spacing.small),
    )
}

/**
 * A label at the start and a value at the end of one line. Large text: when both don't fit, the value goes on its own
 * line under the label instead of wrapping mid-number ("$131. / 17").
 */
@Composable
private fun LabelValueRow(
    label: String,
    value: String?,
    style: TextStyle,
    modifier: Modifier = Modifier,
    labelModifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val fits = value == null ||
            rememberTextWidth(label, style) + rememberTextWidth(value, style) + GameDealsCustomTheme.spacing.medium <= maxWidth
        if (fits) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(modifier = labelModifier, text = label, style = style)
                Spacer(Modifier.weight(1f))
                value?.let { Text(text = it, style = style) }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(modifier = labelModifier, text = label, style = style)
                Text(modifier = Modifier.fillMaxWidth(), text = value!!, style = style, textAlign = TextAlign.End)
            }
        }
    }
}

@Composable
private fun BundleGameRow(
    game: Bundle.BundleGame,
    price: BundleGamePrice?,
    onClick: () -> Unit,
) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(GameDealsCustomTheme.spacing.small)) {
            // Large text: with too little room beside the picture for a typical title, or for the shop's name on a line
            // of its own, the title and prices go under it (on iPhone the name split as "Green" / "ManGaming").
            val besideRoom = maxWidth - GAME_PICTURE_WIDTH - GameDealsCustomTheme.spacing.medium
            val shopRoom = rememberTextWidth(price?.bestShopName.orEmpty(), MaterialTheme.typography.bodyMedium)
            val stacked = besideRoom < rememberTextWidth(GAME_TITLE_SAMPLE, MaterialTheme.typography.bodyLarge) * GAME_TITLE_AT ||
                besideRoom < shopRoom
            val picture: @Composable () -> Unit = {
                AsyncImage(
                    model = game.artwork.thumbnail,
                    contentDescription = stringResource(Res.string.bundle_detail_game_image, game.title),
                    error = painterResource(CommonRes.drawable.videogame_thumb),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = GAME_PICTURE_WIDTH, height = 54.dp)
                        .clip(RoundedCornerShape(GameDealsCustomTheme.spacing.extraSmall)),
                )
            }
            val texts: @Composable (Modifier) -> Unit = { textModifier ->
                Column(modifier = textModifier, verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                    Text(
                        text = game.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = scaledMaxLines(if (stacked) 3 else 2),
                        overflow = TextOverflow.Ellipsis,
                    )
                    BundleGamePriceLines(price)
                }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                    picture()
                    texts(Modifier.fillMaxWidth())
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    picture()
                    texts(Modifier.weight(1f).padding(start = GameDealsCustomTheme.spacing.medium))
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BundleGamePriceLines(price: BundleGamePrice?) {
    val bestPrice = price?.bestPriceDenominated
    if (bestPrice == null) {
        Text(
            text = stringResource(Res.string.bundle_detail_no_deal),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    // Price + shop, with the regular (pre-discount) price struck through beside it when discounted.
    // A flow row, so with large text the struck regular price moves under the price instead of squeezing it.
    FlowRow(
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
    ) {
        // Keeps the shop's name whole: with large text on iPhone it split as "GreenManGamin" / "g".
        BreakableText(
            text = price.bestShopName?.let { stringResource(Res.string.bundle_detail_price_at, bestPrice, it) } ?: bestPrice,
            style = MaterialTheme.typography.bodyMedium,
        )
        price.bestRegularDenominated?.takeIf { it != bestPrice }?.let { regular ->
            Text(
                text = regular,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textDecoration = TextDecoration.LineThrough,
            )
        }
    }
    // The deal rows' badge group: [voucher] [-XX%] [N|H|S], one letter at most. Draws nothing when none apply.
    DealBadgeCluster(
        discountPercent = price.bestCutPercent ?: 0,
        hasVoucher = price.bestHasVoucher,
        isNewHistoricalLow = price.bestIsNewHistoricalLow,
        isLowestEver = price.bestIsLowestEver,
        isStoreLow = price.bestIsStoreLow,
    )
    price.historicalLowDenominated?.let { low ->
        Text(
            text = stringResource(Res.string.bundle_detail_historical_low, low),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun OverallValueCard(summary: BundleValueSummary) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(GameDealsCustomTheme.spacing.medium),
            verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall),
        ) {
            Text(
                modifier = Modifier.semantics { heading() },
                text = stringResource(Res.string.bundle_detail_value_title),
                style = MaterialTheme.typography.titleMedium,
            )
            summary.currentValueDenominated?.let { ValueLine(stringResource(Res.string.bundle_detail_value_current), it) }
            summary.historicalLowDenominated?.let { ValueLine(stringResource(Res.string.bundle_detail_value_low), it) }
            summary.bundlePriceDenominated?.let { ValueLine(stringResource(Res.string.bundle_detail_value_bundle_price), it) }
            summary.savingsPercent?.let { savings ->
                Text(
                    text = stringResource(Res.string.bundle_detail_value_savings, savings),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.tertiary,
                )
            }
            if (summary.pricedGames < summary.totalGames) {
                Text(
                    text = stringResource(Res.string.bundle_detail_value_partial, summary.pricedGames, summary.totalGames),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ValueLine(label: String, value: String) {
    LabelValueRow(label = label, value = value, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun BundleFooter(bundle: Bundle) {
    Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
        HorizontalDivider(modifier = Modifier.padding(vertical = GameDealsCustomTheme.spacing.small))
        bundle.publishEpochMs?.let { published ->
            Text(
                text = stringResource(Res.string.bundle_detail_published, formatBundlePublished(published)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        bundle.expiryEpochMs?.let { expiry ->
            Text(
                text = stringResource(Res.string.bundle_detail_expiry, formatBundleExpiry(expiry)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Preview
@Composable
private fun BundleDetailScreenPreview() {
    val games = persistentListOf(
        Bundle.BundleGame("a", "Descenders"),
        Bundle.BundleGame("b", "MudRunner"),
        Bundle.BundleGame("c", "DRIFT CE"),
    )
    val prices: ImmutableMap<String, BundleGamePrice> = listOf(
        BundleGamePrice(
            gameId = "a",
            bestShopName = "Steam",
            bestPriceValue = 4.59,
            bestPriceDenominated = "€4.59",
            bestCutPercent = 80,
            bestRegularDenominated = "€22.99",
            bestIsNewHistoricalLow = true,
            historicalLowValue = 4.59,
            historicalLowDenominated = "€4.59",
            currency = "EUR",
        ),
        BundleGamePrice(
            gameId = "c",
            bestShopName = "GamesPlanet",
            bestPriceValue = 4.49,
            bestPriceDenominated = "€4.49",
            bestCutPercent = 76,
            bestRegularDenominated = "€18.99",
            bestHasVoucher = true,
            historicalLowValue = 3.99,
            historicalLowDenominated = "€3.99",
            currency = "EUR",
        ),
    ).associateBy { it.gameId }.toImmutableMap()
    GameDealsTheme {
        BundleDetailScreenContent(
            state = BundleDetailScreenData.Data(
                bundle = Bundle(
                    id = 1,
                    title = "Redline Racing Bundle",
                    storeName = "Humble Store",
                    url = "https://example.com/1",
                    expiryEpochMs = 1_999_999_999_000L,
                    gameCount = 3,
                    priceDenominated = "€5.38",
                    games = games,
                    publishEpochMs = 1_749_400_000_000L,
                    isMature = false,
                    details = "Some proceeds go to support charity. Keys expire — please redeem before the date shown.",
                    priceValue = 5.38,
                    tiers = persistentListOf(
                        Bundle.Tier(priceDenominated = "€5.38", priceValue = 5.38, games = games),
                    ),
                ),
                prices = prices,
                valueSummary = BundleValueSummary(
                    currentValueDenominated = "€132.01",
                    historicalLowDenominated = "€29.55",
                    bundlePriceDenominated = "€5.38",
                    savingsPercent = 92,
                    pricedGames = 2,
                    totalGames = 3,
                ),
            ),
            gamePeek = null,
            waitlistIds = persistentSetOf(),
            collectionIds = persistentSetOf(),
            ignoredIds = persistentSetOf(),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            goToWeb = { _, _ -> },
            onGameClick = {},
            onPeekGame = { _, _, _ -> },
            onToggleWaitlist = {},
            onToggleCollection = {},
            onToggleIgnore = {},
            onDismissPeek = {},
            onShare = {},
            onRetryPeek = {},
            onRetry = {},
        )
    }
}

private val GAME_PICTURE_WIDTH = 96.dp
private const val GAME_TITLE_SAMPLE = "Red Dead Redemption"
private const val GAME_TITLE_AT = 0.6f
