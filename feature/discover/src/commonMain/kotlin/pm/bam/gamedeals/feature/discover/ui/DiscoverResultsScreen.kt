package pm.bam.gamedeals.feature.discover.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel
import pm.bam.gamedeals.common.ui.SingleEventEffect
import pm.bam.gamedeals.common.ui.a11y.politeLiveRegion
import pm.bam.gamedeals.common.ui.components.DealListRow
import pm.bam.gamedeals.common.ui.signals.isRare
import pm.bam.gamedeals.common.ui.signals.reviewText
import pm.bam.gamedeals.common.ui.devices.deviceChips
import pm.bam.gamedeals.common.ui.signals.rememberGameSignals
import pm.bam.gamedeals.common.ui.deal.GamePeekSheet
import pm.bam.gamedeals.common.ui.share.DealShareSheet
import pm.bam.gamedeals.common.ui.share.rememberDealSharer
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.BundleGamePrice
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.TagDiscoveryResult
import pm.bam.gamedeals.feature.discover.generated.resources.Res
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.generated.resources.library_action_failed
import pm.bam.gamedeals.feature.discover.generated.resources.discover_navigation_back
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_empty
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_error
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_load_more_error
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_no_price
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_retry
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_row_description
import pm.bam.gamedeals.feature.discover.generated.resources.discover_results_title
import pm.bam.gamedeals.feature.discover.ui.DiscoverResultsViewModel.ResultsScreenData
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_add_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_remove_action
import pm.bam.gamedeals.common.navigation.SignInPromptController

// Fire a load-more once the user scrolls within this many rows of the end of the loaded page.
private const val LOAD_MORE_THRESHOLD = 5

@Composable
internal fun DiscoverResultsScreen(
    onBack: () -> Unit,
    goToGame: (gameId: String) -> Unit,
    goToWeb: (url: String) -> Unit,
    viewModel: DiscoverResultsViewModel = koinViewModel(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val actionFailed = stringResource(CommonRes.string.library_action_failed)
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val waitlistIds by viewModel.waitlistIds.collectAsStateWithLifecycle()
    val collectionIds by viewModel.collectionIds.collectAsStateWithLifecycle()
    val ignoredIds by viewModel.ignoredIds.collectAsStateWithLifecycle()
    val storeIconsByName by viewModel.storeIconsByName.collectAsStateWithLifecycle()
    val gamePeek by viewModel.gamePeek.collectAsStateWithLifecycle()
    val loadMoreError = stringResource(Res.string.discover_results_load_more_error)
    val loadMoreRetry = stringResource(Res.string.discover_results_retry)

    val dealSharer = rememberDealSharer()
    DealShareSheet(dealSharer)
    SingleEventEffect(viewModel.events) { event ->
        when (event) {
            // A failed page isn't retried by itself (that could loop), so the message offers it.
            DiscoverResultsViewModel.DiscoverResultsUiEvent.LoadMoreError ->
                if (snackbarHostState.showSnackbar(loadMoreError, actionLabel = loadMoreRetry) == SnackbarResult.ActionPerformed) {
                    viewModel.loadNextPage()
                }
            DiscoverResultsViewModel.DiscoverResultsUiEvent.SignInRequired -> SignInPromptController.request()
            DiscoverResultsViewModel.DiscoverResultsUiEvent.ActionFailed -> snackbarHostState.showSnackbar(actionFailed)
            is DiscoverResultsViewModel.DiscoverResultsUiEvent.ShareDeal -> dealSharer.share(event.share)
        }
    }

    Box(Modifier.fillMaxSize()) {
        DiscoverResultsContent(
            state = state,
            waitlistIds = waitlistIds,
            collectionIds = collectionIds,
            storeIconsByName = storeIconsByName,
            snackbarHostState = snackbarHostState,
            onBack = onBack,
            onLoadMore = { viewModel.loadNextPage() },
            onRetry = { viewModel.retry() },
            // Every result is ITAD-tracked, so a tap opens the shared peek sheet (same as Home/Deals).
            onResultClick = { result -> viewModel.peekGame(result.gameId, result.title, result.coverImageUrl) },
        )

        val peekGameId = gamePeek?.gameId?.takeIf { it.isNotEmpty() }
        GamePeekSheet(
            snackbarHostState = snackbarHostState,
            data = gamePeek,
            isWaitlisted = peekGameId?.let { it in waitlistIds } == true,
            isCollected = peekGameId?.let { it in collectionIds } == true,
            isIgnored = peekGameId?.let { it in ignoredIds } == true,
            onDismiss = { viewModel.dismissPeek() },
            onShare = { peekData -> viewModel.onShareClicked(peekData) },
            onToggleWaitlist = { gameId -> viewModel.toggleWaitlist(gameId) },
            onToggleCollection = { gameId -> viewModel.toggleCollection(gameId) },
            onToggleIgnore = { gameId -> viewModel.toggleIgnore(gameId) },
            goToWeb = { url, _ -> goToWeb(url) },
            onViewGamePage = { peekData -> goToGame(peekData.gameId) },
            onRetry = { viewModel.retryPeek() },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DiscoverResultsContent(
    state: ResultsScreenData,
    waitlistIds: ImmutableSet<String> = persistentSetOf(),
    collectionIds: ImmutableSet<String> = persistentSetOf(),
    storeIconsByName: Map<String, String?> = emptyMap(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onBack: () -> Unit,
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onResultClick: (TagDiscoveryResult) -> Unit,
) {
    val listState = rememberLazyListState()
    val shouldLoadMore by remember(state.results.size) {
        derivedStateOf {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            state.results.isNotEmpty() && lastVisible >= state.results.size - LOAD_MORE_THRESHOLD
        }
    }
    // Also keyed on the upstream cursor: a page of games already shown adds nothing to the list, so the user is still at
    // its end and the next page has to follow without the "near the end" signal changing.
    LaunchedEffect(shouldLoadMore, state.loadedOffset) {
        if (shouldLoadMore) onLoadMore()
    }

    val noPriceLabel = stringResource(Res.string.discover_results_no_price)
    val signals = rememberGameSignals(state.results.map { it.gameId })

    Surface(color = MaterialTheme.colorScheme.background) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    title = { Text(stringResource(Res.string.discover_results_title)) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = stringResource(Res.string.discover_navigation_back),
                            )
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding: PaddingValues ->
            Box(Modifier.fillMaxSize().padding(innerPadding)) {
                when (state.status) {
                    ResultsScreenData.Status.LOADING -> CircularProgressIndicator(
                        Modifier.fillMaxSize().wrapContentSize(Alignment.Center),
                    )

                    ResultsScreenData.Status.EMPTY -> Text(
                        text = stringResource(Res.string.discover_results_empty),
                        modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center).politeLiveRegion(),
                    )

                    ResultsScreenData.Status.ERROR -> Column(
                        modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(stringResource(Res.string.discover_results_error), modifier = Modifier.politeLiveRegion())
                        TextButton(onClick = onRetry) { Text(stringResource(Res.string.discover_results_retry)) }
                    }

                    ResultsScreenData.Status.DATA -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(vertical = GameDealsCustomTheme.spacing.small),
                        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
                    ) {
                        items(items = state.results, key = { it.igdbId }) { result ->
                            val price = result.price
                            val salePrice = price?.bestPriceDenominated
                            DealListRow(
                                title = result.title,
                                contentDescription = stringResource(Res.string.discover_results_row_description, result.title),
                                onClick = { onResultClick(result) },
                                imageUrl = result.coverImageUrl,
                                salePrice = salePrice,
                                regularPrice = price?.bestRegularDenominated,
                                // Tracked on ITAD but no current deal → a neutral "No current deal" chip.
                                neutralChip = if (salePrice == null) noPriceLabel else null,
                                discountPercent = price?.bestCutPercent ?: 0,
                                hasVoucher = price?.bestHasVoucher ?: false,
                                isNewHistoricalLow = price?.bestIsNewHistoricalLow ?: false,
                                isStoreLow = price?.bestIsStoreLow ?: false,
                                isLowestEver = price?.bestIsLowestEver ?: false,
                                storeName = price?.bestShopName,
                                storeIconUrl = price?.bestShopName?.let { storeIconsByName[it] },
                                isWaitlisted = result.gameId in waitlistIds,
                                isCollected = result.gameId in collectionIds,
                                isRare = salePrice != null && signals.isRare(result.gameId, price?.bestCutPercent ?: 0),
                                reviewText = signals.reviewText(result.gameId),
                                deviceChips = signals.deviceChips(result.gameId, price?.bestPlatforms ?: CopyPlatforms.Unknown),
                            )
                        }
                        if (state.appending) {
                            item(key = "discover-load-more-spinner") {
                                CircularProgressIndicator(Modifier.fillMaxWidth().wrapContentSize(Alignment.Center))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Preview
@Composable
private fun DiscoverResultsContent_Data_Preview() {
    GameDealsTheme {
        DiscoverResultsContent(
            state = ResultsScreenData(
                status = ResultsScreenData.Status.DATA,
                results = persistentListOf(
                    TagDiscoveryResult(
                        igdbId = 1L, gameId = "itad-1", title = "Hades", coverImageUrl = null,
                        price = BundleGamePrice(
                            gameId = "itad-1", bestShopName = "Steam", bestPriceValue = 12.49,
                            bestPriceDenominated = "$12.49", bestCutPercent = 50,
                            bestRegularDenominated = "$24.99",
                            historicalLowValue = 9.99, historicalLowDenominated = "$9.99",
                        ),
                    ),
                    // Tracked on ITAD but no current deal → "No current deal" chip.
                    TagDiscoveryResult(
                        igdbId = 2L, gameId = "itad-2", title = "Tracked, No Deal", coverImageUrl = null, price = null,
                    ),
                ),
            ),
            onBack = {},
            onLoadMore = {},
            onRetry = {},
            onResultClick = {},
        )
    }
}
