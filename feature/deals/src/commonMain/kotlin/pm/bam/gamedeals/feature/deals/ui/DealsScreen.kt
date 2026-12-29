package pm.bam.gamedeals.feature.deals.ui

import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalDensity
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.BookmarkAdded
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.BottomSheetDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffold
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel
import pm.bam.gamedeals.common.navigation.SearchController
import pm.bam.gamedeals.common.ui.PreviewDeal
import pm.bam.gamedeals.common.ui.a11y.politeLiveRegion
import pm.bam.gamedeals.common.ui.PreviewStore
import pm.bam.gamedeals.common.ui.SingleEventEffect
import pm.bam.gamedeals.common.ui.components.DealListRow
import pm.bam.gamedeals.common.ui.shell.TabSnackbarHost
import pm.bam.gamedeals.common.ui.shell.shellBottomClearance
import pm.bam.gamedeals.common.ui.signals.isRare
import pm.bam.gamedeals.common.ui.signals.reviewText
import pm.bam.gamedeals.common.ui.devices.DeviceChip
import pm.bam.gamedeals.common.ui.devices.deviceChips
import pm.bam.gamedeals.common.ui.devices.DeviceFilterState
import pm.bam.gamedeals.common.ui.devices.LocalDeviceFeature
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.MyDevicesSheet
import pm.bam.gamedeals.common.ui.devices.rememberDeviceFilter
import org.jetbrains.compose.resources.pluralStringResource
import pm.bam.gamedeals.feature.deals.generated.resources.deals_device_filter
import pm.bam.gamedeals.feature.deals.generated.resources.deals_device_hidden
import pm.bam.gamedeals.feature.deals.generated.resources.deals_device_mac_only
import pm.bam.gamedeals.feature.deals.generated.resources.deals_device_not_loading
import pm.bam.gamedeals.feature.deals.generated.resources.deals_device_show_all
import pm.bam.gamedeals.common.ui.signals.rememberGameSignals
import pm.bam.gamedeals.common.ui.adaptive.rememberIsWideLayout
import pm.bam.gamedeals.common.ui.deal.GamePeekContent
import pm.bam.gamedeals.common.ui.deal.GamePeekSheet
import pm.bam.gamedeals.common.ui.deal.GamePeekSheetData
import pm.bam.gamedeals.common.ui.share.DealShareSheet
import pm.bam.gamedeals.common.ui.share.rememberDealSharer
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Deal
import pm.bam.gamedeals.domain.models.DealFlag
import pm.bam.gamedeals.domain.models.DealsFilter
import pm.bam.gamedeals.domain.models.DealsSortDirection
import pm.bam.gamedeals.domain.models.DealsSortField
import pm.bam.gamedeals.domain.models.ProductType
import pm.bam.gamedeals.domain.models.ReleaseWindow
import pm.bam.gamedeals.domain.models.SavedSearch
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.models.counted
import pm.bam.gamedeals.domain.models.thumbnail
import pm.bam.gamedeals.feature.deals.generated.resources.Res
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.generated.resources.library_action_failed
import pm.bam.gamedeals.feature.deals.generated.resources.deals_detail_pane_empty_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_discover_by_tag
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_all_stores
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_button
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_button_count
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_sort
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_stores
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_sheet_title
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_reset
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_chip_any
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_discount
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_discount_tier
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_price
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_price_free
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_price_under
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_type
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_type_game
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_type_dlc
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_type_bundle
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_drm
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_drm_free_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_drm_free_switch_description
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_flag
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_flag_new_low
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_flag_historical_low
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_flag_shop_low
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_reviews
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_reviews_tier
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_section_release
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_release_new
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_release_this_year
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_release_older
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_deal_row_description
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_deal_row_description_waitlisted
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_empty_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_load_more_error_msg
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_loading_error_msg
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_loading_error_retry
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_loading_indicator
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_recent_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_recent_clear
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_saved_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_saved_remove
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_save_action
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_saved_state
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_saved_confirmation
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_no_results_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_result_count
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_result_row_description
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_result_row_description_waitlisted
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_collected
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_direction
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_direction_asc
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_direction_desc
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_expiring
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_hottest
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_lowest_price
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_metacritic
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_metacritic_user
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_newest
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_opencritic
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_popular
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_price_cut
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_release_date
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_steam_players
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_steam_reviews
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_steam_reviews_count
import pm.bam.gamedeals.feature.deals.generated.resources.deals_sort_waitlisted
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.DealsScreenData
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.SearchResultsState
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_add_action
import pm.bam.gamedeals.common.ui.generated.resources.deal_favourite_remove_action
import pm.bam.gamedeals.common.navigation.SignInPromptController

// Trigger a load-more when the user scrolls within this many rows of the end of the loaded page.
private const val LOAD_MORE_THRESHOLD = 5

// Preset thresholds for the single-select filter chip rows (see DealsFilterSheet).
private val CUT_TIERS = listOf(25, 50, 75, 90)
private val STEAM_TIERS = listOf(70, 80, 90)

@Composable
internal fun DealsScreen(
    goToWeb: (url: String, gameTitle: String) -> Unit,
    goToGame: (gameId: String) -> Unit,
    goToDiscover: () -> Unit = {},
    // Tablet detail-pane content injected from :app (which can reach feature:game); null → the wide
    // detail pane falls back to the peek.
    gameDetailPane: (@Composable (gameId: String, canReturnToList: Boolean, onReturnToList: () -> Unit) -> Unit)? = null,
    viewModel: DealsViewModel = koinViewModel(),
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val actionFailed = stringResource(CommonRes.string.library_action_failed)
    val data by viewModel.uiState.collectAsStateWithLifecycle()
    val waitlistIds by viewModel.waitlistIds.collectAsStateWithLifecycle()
    val collectionIds by viewModel.collectionIds.collectAsStateWithLifecycle()
    val ignoredIds by viewModel.ignoredIds.collectAsStateWithLifecycle()
    val stores by viewModel.stores.collectAsStateWithLifecycle()
    val selectedShops by viewModel.selectedShops.collectAsStateWithLifecycle()
    val filter by viewModel.filter.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val gamePeek by viewModel.gamePeek.collectAsStateWithLifecycle()
    val discoverEnabled by viewModel.discoverEnabled.collectAsStateWithLifecycle()
    val recentSearches by viewModel.recentSearches.collectAsStateWithLifecycle()
    val savedSearches by viewModel.savedSearches.collectAsStateWithLifecycle()
    val currentSearchSaved by viewModel.currentSearchSaved.collectAsStateWithLifecycle()
    val loadMoreError = stringResource(Res.string.deals_screen_load_more_error_msg)
    val loadMoreRetry = stringResource(Res.string.deals_screen_loading_error_retry)
    val searchSavedConfirmation = stringResource(Res.string.deals_search_saved_confirmation)

    var showFilters by rememberSaveable { mutableStateOf(false) }

    // The search input lives in the app-shell toolbar; mirror its active query into the VM so this tab
    // shows results (submit-only) and falls back to the deals feed when the search is cleared.
    val activeSearch by SearchController.activeQuery.collectAsStateWithLifecycle()
    LaunchedEffect(activeSearch) {
        viewModel.setSearchQuery(activeSearch.orEmpty())
    }

    val dealSharer = rememberDealSharer()
    DealShareSheet(dealSharer)
    SingleEventEffect(viewModel.events) { event ->
        when (event) {
            is DealsViewModel.DealsUiEvent.ShareDeal -> dealSharer.share(event.share)
            // A failed page isn't retried by itself (that could loop), so the message offers it.
            DealsViewModel.DealsUiEvent.LoadMoreError ->
                if (snackbarHostState.showSnackbar(loadMoreError, actionLabel = loadMoreRetry) == SnackbarResult.ActionPerformed) {
                    viewModel.loadNextPage()
                }
            DealsViewModel.DealsUiEvent.SignInRequired -> SignInPromptController.request()
            DealsViewModel.DealsUiEvent.ActionFailed -> snackbarHostState.showSnackbar(actionFailed)
            DealsViewModel.DealsUiEvent.SearchSaved -> snackbarHostState.showSnackbar(searchSavedConfirmation)
        }
    }

    DealsContent(
        isWide = rememberIsWideLayout(),
        gameDetailPane = gameDetailPane,
        data = data,
        waitlistIds = waitlistIds,
        collectionIds = collectionIds,
        ignoredIds = ignoredIds,
        stores = stores,
        selectedShops = selectedShops,
        filter = filter,
        searchQuery = searchQuery,
        searchResults = searchResults,
        recentSearches = recentSearches,
        savedSearches = savedSearches,
        searchSaved = currentSearchSaved,
        showFilters = showFilters,
        gamePeek = gamePeek,
        discoverEnabled = discoverEnabled,
        snackbarHostState = snackbarHostState,
        onSelectSortField = { viewModel.setSortField(it) },
        onSelectSortDirection = { viewModel.setSortDirection(it) },
        onToggleShop = { viewModel.toggleShop(it) },
        onClearShops = { viewModel.clearShopFilter() },
        onSetMinCut = { viewModel.setMinCut(it) },
        onSetMaxPrice = { viewModel.setMaxPrice(it) },
        onToggleType = { viewModel.toggleType(it) },
        onSetDrmFree = { viewModel.setDrmFree(it) },
        onSetFlag = { viewModel.setFlag(it) },
        onSetMinSteam = { viewModel.setMinSteam(it) },
        onSetRelease = { viewModel.setRelease(it) },
        onClearFilters = { viewModel.clearFilters() },
        onShowFiltersChange = { showFilters = it },
        onLoadMore = { viewModel.loadNextPage() },
        onRetry = { viewModel.retry() },
        onPeekGame = { gameId, gameName, thumb -> viewModel.peekGame(gameId, gameName, thumb) },
        onDismissPeek = { viewModel.dismissPeek() },
        onShare = { peekData -> viewModel.onShareClicked(peekData) },
        onToggleWaitlist = { gameId -> viewModel.toggleWaitlist(gameId) },
        onToggleCollection = { gameId -> viewModel.toggleCollection(gameId) },
        onToggleIgnore = { gameId -> viewModel.toggleIgnore(gameId) },
        onRetryPeek = {
            viewModel.gamePeek.value?.let { peek -> viewModel.peekGame(peek.gameId, peek.gameName, peek.thumb) }
        },
        onDiscover = goToDiscover,
        onRunSearch = { query -> SearchController.search(query) },
        onApplySavedSearch = { saved ->
            viewModel.applySavedFilter(saved.filter)
            SearchController.search(saved.query)
        },
        onRemoveSavedSearch = { name -> viewModel.removeSavedSearch(name) },
        onClearRecentSearches = { viewModel.clearRecentSearches() },
        onSaveCurrentSearch = { viewModel.saveCurrentSearch() },
        goToWeb = goToWeb,
        goToGame = goToGame,
    )
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3AdaptiveApi::class, ExperimentalComposeUiApi::class)
@Composable
internal fun DealsContent(
    isWide: Boolean = false,
    gameDetailPane: (@Composable (gameId: String, canReturnToList: Boolean, onReturnToList: () -> Unit) -> Unit)? = null,
    data: DealsScreenData,
    waitlistIds: ImmutableSet<String>,
    collectionIds: ImmutableSet<String> = persistentSetOf(),
    ignoredIds: ImmutableSet<String> = persistentSetOf(),
    stores: ImmutableList<Store> = persistentListOf(),
    selectedShops: ImmutableSet<Int> = persistentSetOf(),
    filter: DealsFilter = DealsFilter(),
    searchQuery: String = "",
    searchResults: SearchResultsState = SearchResultsState.Idle,
    recentSearches: ImmutableList<String> = persistentListOf(),
    savedSearches: ImmutableList<SavedSearch> = persistentListOf(),
    searchSaved: Boolean = false,
    showFilters: Boolean = false,
    gamePeek: GamePeekSheetData? = null,
    discoverEnabled: Boolean = false,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onSelectSortField: (DealsSortField) -> Unit,
    onSelectSortDirection: (DealsSortDirection) -> Unit = {},
    onToggleShop: (Int) -> Unit = {},
    onClearShops: () -> Unit = {},
    onSetMinCut: (Int?) -> Unit = {},
    onSetMaxPrice: (Double?) -> Unit = {},
    onToggleType: (ProductType) -> Unit = {},
    onSetDrmFree: (Boolean) -> Unit = {},
    onSetFlag: (DealFlag?) -> Unit = {},
    onSetMinSteam: (Int?) -> Unit = {},
    onSetRelease: (ReleaseWindow?) -> Unit = {},
    onClearFilters: () -> Unit = {},
    onShowFiltersChange: (Boolean) -> Unit = {},
    onRunSearch: (query: String) -> Unit = {},
    onApplySavedSearch: (SavedSearch) -> Unit = {},
    onRemoveSavedSearch: (name: String) -> Unit = {},
    onClearRecentSearches: () -> Unit = {},
    onSaveCurrentSearch: () -> Unit = {},
    onLoadMore: () -> Unit,
    onRetry: () -> Unit,
    onPeekGame: (gameId: String, gameName: String, thumb: String?) -> Unit,
    onDismissPeek: () -> Unit,
    onShare: (data: GamePeekSheetData.Data) -> Unit,
    onToggleWaitlist: (gameId: String) -> Unit = {},
    onToggleCollection: (gameId: String) -> Unit = {},
    onToggleIgnore: (gameId: String) -> Unit = {},
    onRetryPeek: () -> Unit = {},
    onDiscover: () -> Unit = {},
    goToWeb: (url: String, gameTitle: String) -> Unit,
    goToGame: (gameId: String) -> Unit = {},
) {
    val searching = searchQuery.isNotBlank()
    // Hide ignored games from the deals list. Paging still tracks the full fetched list (offset),
    // so only the rendered list is filtered; the id set is Room-backed (correct on cold start + offline).
    val visibleDeals = remember(data.deals, ignoredIds) { data.deals.filter { it.gameID !in ignoredIds } }
    val errorMessage = stringResource(Res.string.deals_screen_loading_error_msg)
    val errorRetry = stringResource(Res.string.deals_screen_loading_error_retry)
    val storesById = remember(stores) { stores.associateBy(Store::storeID) }

    val filterActiveCount = selectedShops.size + filter.activeCount

    if (data.status == DealsScreenData.Status.ERROR && !searching) {
        LaunchedEffect(snackbarHostState) {
            val result = snackbarHostState.showSnackbar(message = errorMessage, actionLabel = errorRetry)
            if (result == SnackbarResult.ActionPerformed) onRetry()
        }
    }

    Scaffold(
        // The app shell owns the top bar + bottom nav and already insets the NavHost; this inner
        // Scaffold only hosts the snackbar, so it contributes no insets of its own.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { TabSnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding: PaddingValues ->
        Box(
            modifier = Modifier
                .padding(innerPadding)
                .fillMaxSize(),
        ) {
            if (isWide) {
                // Tablet: list + detail side by side (Expanded) or list→detail nav (Medium). Selection is
                // the same `gamePeek` VM state the phone bottom sheet uses; tapping a row loads the peek
                // and drives the scaffold navigator to reveal the detail pane.
                val scope = rememberCoroutineScope()
                val navigator = rememberListDetailPaneScaffoldNavigator<Nothing>()
                // Medium (portrait tablet) shows one pane at a time; back returns list→detail. Expanded
                // (landscape tablet) shows both, where there's nothing to pop.
                BackHandler(enabled = navigator.canNavigateBack()) {
                    scope.launch { navigator.navigateBack() }
                }
                ListDetailPaneScaffold(
                    directive = navigator.scaffoldDirective,
                    value = navigator.scaffoldValue,
                    listPane = {
                        AnimatedPane {
                            DealsListPane(
                                data = data,
                                visibleDeals = visibleDeals,
                                searching = searching,
                                searchResults = searchResults,
                                waitlistIds = waitlistIds,
                                collectionIds = collectionIds,
                                ignoredIds = ignoredIds,
                                storesById = storesById,
                                errorMessage = errorMessage,
                                filterActiveCount = filterActiveCount,
                                discoverEnabled = discoverEnabled,
                                recentSearches = recentSearches,
                                savedSearches = savedSearches,
                                searchSaved = searchSaved,
                                onShowFilters = { onShowFiltersChange(true) },
                                onDiscover = onDiscover,
                                onLoadMore = onLoadMore,
                                onRunSearch = onRunSearch,
                                onApplySavedSearch = onApplySavedSearch,
                                onRemoveSavedSearch = onRemoveSavedSearch,
                                onClearRecentSearches = onClearRecentSearches,
                                onSaveCurrentSearch = onSaveCurrentSearch,
                                onPeekGame = { gameId, gameName, thumb ->
                                    onPeekGame(gameId, gameName, thumb)
                                    scope.launch { navigator.navigateTo(ListDetailPaneScaffoldRole.Detail) }
                                },
                            )
                        }
                    },
                    detailPane = {
                        AnimatedPane {
                            val selectedGameId = gamePeek?.gameId?.takeIf { it.isNotEmpty() }
                            // Portrait tablet (single-pane): tapping a row swaps the list out for this
                            // pane, so move focus into it — otherwise TalkBack / keyboard focus is
                            // stranded on the now-hidden list. Requesting focus on this non-focusable
                            // wrapper delegates to its first focusable child (a real element, not an
                            // empty stop). Skipped in dual-pane (Expanded), where the list stays visible
                            // and stealing focus to the detail would be wrong. Keyed on the selection so
                            // each new pick re-focuses.
                            val detailFocusRequester = remember { FocusRequester() }
                            val canReturnToList = navigator.canNavigateBack()
                            LaunchedEffect(selectedGameId, canReturnToList) {
                                if (selectedGameId != null && canReturnToList) {
                                    runCatching { detailFocusRequester.requestFocus() }
                                }
                            }
                            Box(modifier = Modifier.fillMaxSize().focusRequester(detailFocusRequester)) {
                                if (gameDetailPane == null) {
                                    // No slot (previews/tests): fall back to the peek (also handles upcoming
                                    // games with no id, and the no-selection placeholder).
                                    DealDetailPane(
                                        gamePeek = gamePeek,
                                        waitlistIds = waitlistIds,
                                        collectionIds = collectionIds,
                                        ignoredIds = ignoredIds,
                                        goToWeb = goToWeb,
                                        goToGame = goToGame,
                                        onShare = onShare,
                                        onToggleWaitlist = onToggleWaitlist,
                                        onToggleCollection = onToggleCollection,
                                        onToggleIgnore = onToggleIgnore,
                                        onRetryPeek = onRetryPeek,
                                    )
                                } else if (selectedGameId != null) {
                                    // :app injected the full game page — render it for the selected game.
                                    // canReturnToList is true only in single-pane (portrait), where the
                                    // scaffold's back is what returns to the list.
                                    gameDetailPane(selectedGameId, canReturnToList) {
                                        scope.launch { navigator.navigateBack() }
                                    }
                                } else {
                                    DealDetailPlaceholder()
                                }
                            }
                        }
                    },
                )
            } else {
                // Phone (incl. landscape): unchanged — single-column list + the quick-glance bottom sheet.
                DealsListPane(
                    data = data,
                    visibleDeals = visibleDeals,
                    searching = searching,
                    searchResults = searchResults,
                    waitlistIds = waitlistIds,
                    collectionIds = collectionIds,
                    ignoredIds = ignoredIds,
                    storesById = storesById,
                    errorMessage = errorMessage,
                    filterActiveCount = filterActiveCount,
                    discoverEnabled = discoverEnabled,
                    recentSearches = recentSearches,
                    savedSearches = savedSearches,
                    searchSaved = searchSaved,
                    onShowFilters = { onShowFiltersChange(true) },
                    onDiscover = onDiscover,
                    onLoadMore = onLoadMore,
                    onRunSearch = onRunSearch,
                    onApplySavedSearch = onApplySavedSearch,
                    onRemoveSavedSearch = onRemoveSavedSearch,
                    onClearRecentSearches = onClearRecentSearches,
                    onSaveCurrentSearch = onSaveCurrentSearch,
                    onPeekGame = onPeekGame,
                )

                val peekGameId = gamePeek?.gameId?.takeIf { it.isNotEmpty() }
                GamePeekSheet(
                    snackbarHostState = snackbarHostState,
                    data = gamePeek,
                    isWaitlisted = peekGameId?.let { it in waitlistIds } == true,
                    isCollected = peekGameId?.let { it in collectionIds } == true,
                    isIgnored = peekGameId?.let { it in ignoredIds } == true,
                    goToWeb = goToWeb,
                    onViewGamePage = { peekData -> goToGame(peekData.gameId) },
                    onDismiss = { onDismissPeek() },
                    onShare = { peekData -> onShare(peekData) },
                    onToggleWaitlist = onToggleWaitlist,
                    onToggleCollection = onToggleCollection,
                    onToggleIgnore = onToggleIgnore,
                    onRetry = onRetryPeek,
                )
            }

            DealsFilterSheet(
                show = showFilters,
                onDismiss = { onShowFiltersChange(false) },
                selectedSortField = data.sortField,
                selectedSortDirection = data.sortDirection,
                onSelectSortField = onSelectSortField,
                onSelectSortDirection = onSelectSortDirection,
                stores = stores,
                selectedShops = selectedShops,
                onToggleShop = onToggleShop,
                onClearShops = onClearShops,
                filter = filter,
                priceCurrency = data.priceCurrency,
                onSetMinCut = onSetMinCut,
                onSetMaxPrice = onSetMaxPrice,
                onToggleType = onToggleType,
                onSetDrmFree = onSetDrmFree,
                onSetFlag = onSetFlag,
                onSetMinSteam = onSetMinSteam,
                onSetRelease = onSetRelease,
                onClearFilters = onClearFilters,
            )
        }
    }
}

/**
 * The list/browse column shared by the phone layout and the tablet scaffold's list pane: the Filter bar
 * (browse mode only) above the deals feed / search results, including the scroll-driven load-more.
 */
@Composable
private fun DealsListPane(
    data: DealsScreenData,
    visibleDeals: List<Deal>,
    searching: Boolean,
    searchResults: SearchResultsState,
    waitlistIds: ImmutableSet<String>,
    collectionIds: ImmutableSet<String>,
    ignoredIds: ImmutableSet<String>,
    storesById: Map<Int, Store>,
    errorMessage: String,
    filterActiveCount: Int,
    discoverEnabled: Boolean,
    recentSearches: ImmutableList<String>,
    savedSearches: ImmutableList<SavedSearch>,
    searchSaved: Boolean,
    onShowFilters: () -> Unit,
    onDiscover: () -> Unit,
    onLoadMore: () -> Unit,
    onRunSearch: (query: String) -> Unit,
    onApplySavedSearch: (SavedSearch) -> Unit,
    onRemoveSavedSearch: (name: String) -> Unit,
    onClearRecentSearches: () -> Unit,
    onSaveCurrentSearch: () -> Unit,
    onPeekGame: (gameId: String, gameName: String, thumb: String?) -> Unit,
) {
    val listState = rememberLazyListState()

    // Load-more: fire once the user scrolls within LOAD_MORE_THRESHOLD rows of the end. The VM guards
    // against duplicate/exhausted calls (appending / endReached / non-Data state). Browse mode only.
    val signals = rememberGameSignals(visibleDeals.map { it.gameID })
    // Steam Deck and Linux: with "Works on my devices" on, hide only games known not to run on any of the user's devices
    // (Valve rates them Unsupported there). For Mac alone the page itself holds only Mac deals. Games without known ratings stay, so a slow or failed ratings load never empties the list. That
    // is rarely more than one game in ten, so a whole page is practically never hidden and paging can't run away.
    val copies = remember(visibleDeals) { visibleDeals.associate { it.gameID to it.platforms } }
    val deviceFilter = rememberDeviceFilter(visibleDeals.map { it.gameID }, signals, copies)
    val listedDeals = remember(visibleDeals, deviceFilter.hidden) { visibleDeals.filter { it.gameID !in deviceFilter.hidden } }
    val shouldLoadMore by remember(listedDeals.size, data.deals.size, searching) {
        derivedStateOf {
            if (searching) return@derivedStateOf false
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            // Also fetch more when the whole loaded page is filtered out (all ignored); the VM guards
            // against duplicate/exhausted calls (appending / endReached).
            data.deals.isNotEmpty() && (listedDeals.isEmpty() || lastVisible >= listedDeals.size - LOAD_MORE_THRESHOLD)
        }
    }
    // Also keyed on the rows loaded so far: a page whose games are all ignored adds nothing to the list, so the user is
    // still at its end and the next page has to follow without the "near the end" signal changing.
    LaunchedEffect(shouldLoadMore, data.loadedCount) {
        if (shouldLoadMore) onLoadMore()
    }

    // Large text and zoom: when the filter buttons can't share one line, the header scrolls away with the list
    // instead of staying pinned (pinned, it covered about a third of the screen).
    val filterLabel = if (filterActiveCount > 0) stringResource(Res.string.deals_filter_button_count, filterActiveCount)
    else stringResource(Res.string.deals_filter_button)
    val discoverLabel = stringResource(Res.string.deals_discover_by_tag)
    val screenWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val headerTight = rememberTextWidth(filterLabel, MaterialTheme.typography.labelLarge) +
        (if (discoverEnabled) rememberTextWidth(discoverLabel, MaterialTheme.typography.labelLarge) else 0.dp) +
        FILTER_BAR_CHROME > screenWidth
    val showsList = !searching && data.status != DealsScreenData.Status.LOADING &&
        !(data.status == DealsScreenData.Status.DATA && data.deals.isEmpty())
    val headerInList = showsList && headerTight
    val header: @Composable () -> Unit = {
        FilterBar(
            activeCount = filterActiveCount,
            onClick = onShowFilters,
            onDiscover = onDiscover,
            showDiscover = discoverEnabled,
        )
        DeviceFilterRow(state = deviceFilter, hiddenCount = deviceFilter.hidden.size)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // The search input lives in the app-shell toolbar; show the Filter bar only in browse
        // mode (during a search the results fill the screen).
        if (!searching && !headerInList) header()

        Box(modifier = Modifier.fillMaxWidth().weight(1f)) {
            when {
                searching -> SearchResultsBody(
                    state = searchResults,
                    ignoredIds = ignoredIds,
                    waitlistIds = waitlistIds,
                    collectionIds = collectionIds,
                    storesById = storesById,
                    errorMessage = errorMessage,
                    searchSaved = searchSaved,
                    onSaveCurrentSearch = onSaveCurrentSearch,
                    onPeekGame = onPeekGame,
                )

                data.status == DealsScreenData.Status.LOADING -> CircularProgressIndicator(
                    modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center)
                )

                // Saved and recent searches stay reachable above the message: a filter that matches nothing is when
                // the user most needs another search.
                data.status == DealsScreenData.Status.DATA && data.deals.isEmpty() -> Column(Modifier.fillMaxSize()) {
                    if (recentSearches.isNotEmpty() || savedSearches.isNotEmpty()) {
                        SearchSuggestions(
                            recent = recentSearches,
                            saved = savedSearches,
                            onRunSearch = onRunSearch,
                            onApplySavedSearch = onApplySavedSearch,
                            onRemoveSavedSearch = onRemoveSavedSearch,
                            onClearRecentSearches = onClearRecentSearches,
                        )
                    }
                    Text(
                        text = stringResource(Res.string.deals_screen_empty_label),
                        modifier = Modifier.fillMaxWidth().weight(1f).wrapContentSize(Alignment.Center).politeLiveRegion(),
                    )
                }

                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    state = listState,
                    // Leave room for the bottom bar so the last row can clear it — the app shell hands screens a
                    // zero bottom inset (see AppShellScaffold).
                    contentPadding = PaddingValues(
                        top = GameDealsCustomTheme.spacing.small,
                        bottom = GameDealsCustomTheme.spacing.small + shellBottomClearance(),
                    ),
                ) {
                    if (headerInList) item(key = "filter-header", contentType = "filter-header") { Column { header() } }
                    // Recent + saved searches — quick re-run affordance above the browse feed (#6). Only
                    // appears once the user has history, so a fresh install isn't cluttered.
                    if (recentSearches.isNotEmpty() || savedSearches.isNotEmpty()) {
                        item(key = "search-suggestions", contentType = "search-suggestions") {
                            SearchSuggestions(
                                recent = recentSearches,
                                saved = savedSearches,
                                onRunSearch = onRunSearch,
                                onApplySavedSearch = onApplySavedSearch,
                                onRemoveSavedSearch = onRemoveSavedSearch,
                                onClearRecentSearches = onClearRecentSearches,
                            )
                        }
                    }
                    items(items = listedDeals, key = { it.dealID }) { deal ->
                        val store = storesById[deal.storeID]
                        val isWaitlisted = deal.gameID in waitlistIds
                        val isCollected = deal.gameID in collectionIds
                        DealListRow(
                            title = deal.title,
                            contentDescription = stringResource(
                                if (isWaitlisted) Res.string.deals_screen_deal_row_description_waitlisted
                                else Res.string.deals_screen_deal_row_description,
                                deal.title, deal.salePriceDenominated,
                            ),
                            onClick = { onPeekGame(deal.gameID, deal.title, deal.artwork.thumbnail) },
                            imageUrl = deal.artwork.thumbnail,
                            salePrice = deal.salePriceDenominated,
                            regularPrice = deal.normalPriceDenominated,
                            discountPercent = deal.savings.roundToInt(),
                            hasVoucher = deal.hasVoucher,
                            isNewHistoricalLow = deal.isNewHistoricalLow,
                            isStoreLow = deal.isStoreLow,
                            isLowestEver = deal.isLowestEver,
                            storeName = store?.storeName,
                            storeIconUrl = store?.iconUrl,
                            isWaitlisted = isWaitlisted,
                            isCollected = isCollected,
                            isRare = signals.isRare(deal.gameID, deal.savings.roundToInt()),
                            reviewText = signals.reviewText(deal.gameID),
                            deviceChips = signals.deviceChips(deal.gameID, deal.platforms),
                        )
                    }
                    if (data.appending) {
                        item(key = "deals-load-more-spinner") {
                            CircularProgressIndicator(
                                modifier = Modifier.fillMaxWidth().wrapContentSize(Alignment.Center)
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * The tablet list-detail *detail pane*: hosts the shared [GamePeekContent] for the selected game
 * (the same peek shown in the phone bottom sheet), or a placeholder when nothing is selected.
 */
@Composable
private fun DealDetailPane(
    gamePeek: GamePeekSheetData?,
    waitlistIds: ImmutableSet<String>,
    collectionIds: ImmutableSet<String>,
    ignoredIds: ImmutableSet<String>,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    goToGame: (gameId: String) -> Unit,
    onShare: (data: GamePeekSheetData.Data) -> Unit,
    onToggleWaitlist: (gameId: String) -> Unit,
    onToggleCollection: (gameId: String) -> Unit,
    onToggleIgnore: (gameId: String) -> Unit,
    onRetryPeek: () -> Unit,
) {
    if (gamePeek == null) {
        DealDetailPlaceholder()
        return
    }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        val peekGameId = gamePeek.gameId.takeIf { it.isNotEmpty() }
        Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            GamePeekContent(
                data = gamePeek,
                isWaitlisted = peekGameId?.let { it in waitlistIds } == true,
                isCollected = peekGameId?.let { it in collectionIds } == true,
                isIgnored = peekGameId?.let { it in ignoredIds } == true,
                onShare = onShare,
                onToggleWaitlist = onToggleWaitlist,
                onToggleCollection = onToggleCollection,
                onToggleIgnore = onToggleIgnore,
                goToWeb = goToWeb,
                onViewGamePage = { peekData -> goToGame(peekData.gameId) },
                onRetry = onRetryPeek,
            )
        }
    }
}

/** Empty-state for the tablet detail pane before a deal is selected. */
@Composable
private fun DealDetailPlaceholder() {
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
        Text(
            text = stringResource(Res.string.deals_detail_pane_empty_label),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center),
        )
    }
}

/**
 * Recent-query and saved-search chips shown above the browse feed (#6). Recent chips re-run a query;
 * saved chips re-apply a query + its stored filter, and carry a remove affordance.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun SearchSuggestions(
    recent: ImmutableList<String>,
    saved: ImmutableList<SavedSearch>,
    onRunSearch: (String) -> Unit,
    onApplySavedSearch: (SavedSearch) -> Unit,
    onRemoveSavedSearch: (String) -> Unit,
    onClearRecentSearches: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GameDealsCustomTheme.spacing.medium, vertical = GameDealsCustomTheme.spacing.small),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
    ) {
        if (saved.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.deals_search_saved_label),
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.semantics { heading() },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                saved.forEach { search ->
                    InputChip(
                        selected = false,
                        onClick = { onApplySavedSearch(search) },
                        label = { Text(search.name) },
                        trailingIcon = {
                            Icon(
                                imageVector = Icons.Filled.Close,
                                contentDescription = stringResource(Res.string.deals_search_saved_remove, search.name),
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable(role = Role.Button) { onRemoveSavedSearch(search.name) },
                            )
                        },
                    )
                }
            }
        }
        if (recent.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.deals_search_recent_label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                TextButton(onClick = onClearRecentSearches) {
                    Text(stringResource(Res.string.deals_search_recent_clear))
                }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                recent.forEach { term ->
                    SuggestionChip(onClick = { onRunSearch(term) }, label = { Text(term) })
                }
            }
        }
    }
}

@Composable
private fun SearchResultsBody(
    state: SearchResultsState,
    ignoredIds: ImmutableSet<String>,
    waitlistIds: ImmutableSet<String>,
    collectionIds: ImmutableSet<String>,
    storesById: Map<Int, Store>,
    errorMessage: String,
    searchSaved: Boolean,
    onSaveCurrentSearch: () -> Unit,
    onPeekGame: (gameId: String, gameName: String, thumb: String?) -> Unit,
) {
    when (state) {
        SearchResultsState.Idle -> Unit

        SearchResultsState.Loading -> {
            val loadingCd = stringResource(Res.string.deals_search_loading_indicator)
            CircularProgressIndicator(
                modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center)
                    .semantics { contentDescription = loadingCd }
            )
        }

        SearchResultsState.NoResults -> Text(
            text = stringResource(Res.string.deals_search_no_results_label),
            modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center).politeLiveRegion(),
        )

        SearchResultsState.Error -> Text(
            text = errorMessage,
            modifier = Modifier.fillMaxSize().wrapContentSize(Alignment.Center).politeLiveRegion(),
        )

        is SearchResultsState.Results -> {
            // Hide ignored games from the results; the id set is Room-backed (cold-start/offline correct).
            val visible = remember(state.results, ignoredIds) { state.results.filter { it.gameID !in ignoredIds } }
    val signals = rememberGameSignals(visible.map { it.gameID })
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                // Leave room for the bottom bar so the last row can clear it (see AppShellScaffold).
                contentPadding = PaddingValues(
                    top = GameDealsCustomTheme.spacing.small,
                    bottom = GameDealsCustomTheme.spacing.small + shellBottomClearance(),
                ),
            ) {
                // "Save this search" pins the active query + current filter as a preset (#6). Once that
                // exact query+filter is pinned, the CTA settles into a non-interactive "Saved" state
                // (removal stays on the saved-search chip's × in the browse state); changing the filter
                // re-enables it so the user can re-pin the updated search.
                item(key = "save-search", contentType = "save-search") {
                    TextButton(
                        onClick = onSaveCurrentSearch,
                        enabled = !searchSaved,
                        modifier = Modifier.padding(horizontal = GameDealsCustomTheme.spacing.small),
                    ) {
                        Icon(
                            imageVector = if (searchSaved) Icons.Filled.BookmarkAdded else Icons.Filled.BookmarkAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = stringResource(
                                if (searchSaved) Res.string.deals_search_saved_state
                                else Res.string.deals_search_save_action
                            ),
                            modifier = Modifier.padding(start = GameDealsCustomTheme.spacing.small),
                        )
                    }
                }
                items(items = visible, key = { it.gameID }) { group ->
                    SearchResultListItem(
                        deal = group.cheapestDeal,
                        dealCount = group.totalDealCount,
                        isWaitlisted = group.gameID in waitlistIds,
                        isCollected = group.gameID in collectionIds,
                        store = storesById[group.cheapestDeal.storeID],
                        isRare = signals.isRare(group.gameID, group.cheapestDeal.savings.roundToInt()),
                        reviewText = signals.reviewText(group.gameID),
                        deviceChips = signals.deviceChips(group.gameID, group.cheapestDeal.platforms),
                        onGame = { onPeekGame(group.gameID, group.cheapestDeal.title, group.cheapestDeal.artwork.thumbnail) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchResultListItem(
    deal: Deal,
    dealCount: Int,
    isWaitlisted: Boolean,
    isCollected: Boolean,
    store: Store?,
    onGame: () -> Unit,
    isRare: Boolean = false,
    reviewText: String? = null,
    deviceChips: List<DeviceChip> = emptyList(),
) {
    val showBadge = dealCount > 1
    // The row's spoken description names the title + cheapest price only; the separate "N deals" badge
    // node carries the count, so we keep it out of the row CD to avoid TalkBack announcing it twice.
    val rowCd = if (isWaitlisted) {
        stringResource(Res.string.deals_search_result_row_description_waitlisted, deal.title, deal.salePriceDenominated)
    } else {
        stringResource(Res.string.deals_search_result_row_description, deal.title, deal.salePriceDenominated)
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DealListRow(
            modifier = Modifier.weight(1f),
            title = deal.title,
            contentDescription = rowCd,
            onClick = onGame,
            imageUrl = deal.artwork.thumbnail,
            salePrice = deal.salePriceDenominated,
            regularPrice = deal.normalPriceDenominated,
            discountPercent = deal.savings.roundToInt(),
            hasVoucher = deal.hasVoucher,
            isNewHistoricalLow = deal.isNewHistoricalLow,
            isStoreLow = deal.isStoreLow,
            isLowestEver = deal.isLowestEver,
            storeName = store?.storeName,
            storeIconUrl = store?.iconUrl,
            isWaitlisted = isWaitlisted,
            isCollected = isCollected,
            isRare = isRare,
            reviewText = reviewText,
            deviceChips = deviceChips,
        )
        if (showBadge) {
            DealCountBadge(count = dealCount)
        }
    }
}

@Composable
private fun DealCountBadge(count: Int) {
    Surface(
        shape = RoundedCornerShape(GameDealsCustomTheme.spacing.small),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Text(
            text = stringResource(Res.string.deals_search_result_count, count),
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(
                horizontal = GameDealsCustomTheme.spacing.small,
                vertical = GameDealsCustomTheme.spacing.extraSmall,
            ),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterBar(
    activeCount: Int,
    onClick: () -> Unit,
    onDiscover: () -> Unit,
    showDiscover: Boolean,
    modifier: Modifier = Modifier,
) {
    // A flow row: with large text "Discover by tag" moves to a second line instead of being squeezed word by word.
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(GameDealsCustomTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        OutlinedButton(onClick = onClick) {
            Icon(Icons.Filled.FilterList, contentDescription = null)
            Text(
                modifier = Modifier.padding(start = GameDealsCustomTheme.spacing.small),
                text = if (activeCount > 0) stringResource(Res.string.deals_filter_button_count, activeCount)
                else stringResource(Res.string.deals_filter_button),
            )
        }
        // Catalogue-wide tag discovery — distinct from the deal-feed filters above. Feature-flagged
        // (FeatureFlag.DiscoverByTag): shown by default; a flag provider can turn it off.
        if (showDiscover) {
            OutlinedButton(onClick = onDiscover) {
                Text(stringResource(Res.string.deals_discover_by_tag))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun DealsFilterSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    selectedSortField: DealsSortField,
    selectedSortDirection: DealsSortDirection,
    onSelectSortField: (DealsSortField) -> Unit,
    onSelectSortDirection: (DealsSortDirection) -> Unit,
    stores: ImmutableList<Store>,
    selectedShops: ImmutableSet<Int>,
    onToggleShop: (Int) -> Unit,
    onClearShops: () -> Unit,
    filter: DealsFilter,
    priceCurrency: String?,
    onSetMinCut: (Int?) -> Unit,
    onSetMaxPrice: (Double?) -> Unit,
    onToggleType: (ProductType) -> Unit,
    onSetDrmFree: (Boolean) -> Unit,
    onSetFlag: (DealFlag?) -> Unit,
    onSetMinSteam: (Int?) -> Unit,
    onSetRelease: (ReleaseWindow?) -> Unit,
    onClearFilters: () -> Unit,
) {
    if (!show) return
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val drmFreeCd = stringResource(Res.string.deals_filter_drm_free_switch_description)
    val anyLabel = stringResource(Res.string.deals_filter_chip_any)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        dragHandle = { BottomSheetDefaults.DragHandle() },
    ) { KeepAppTextScale {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = GameDealsCustomTheme.spacing.large)
                .padding(bottom = GameDealsCustomTheme.spacing.large)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
        ) {
            // Title + "Reset all" (clears the server-side filters only; sort/shops/mature are untouched).
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.deals_filter_sheet_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                if (!filter.isEmpty()) {
                    TextButton(onClick = onClearFilters) {
                        Text(stringResource(Res.string.deals_filter_reset))
                    }
                }
            }

            // Sort field (single-select)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_sort))
            FilterChipRow {
                DealsSortField.entries.forEach { field ->
                    FilterChip(
                        selected = field == selectedSortField,
                        onClick = { onSelectSortField(field) },
                        label = { Text(stringResource(field.labelRes())) },
                    )
                }
            }

            // Sort direction (single-select); selecting a field above resets this to the field's default.
            FilterSectionTitle(stringResource(Res.string.deals_sort_direction))
            FilterChipRow {
                DealsSortDirection.entries.forEach { direction ->
                    FilterChip(
                        selected = direction == selectedSortDirection,
                        onClick = { onSelectSortDirection(direction) },
                        label = { Text(stringResource(direction.labelRes())) },
                    )
                }
            }

            HorizontalDivider()

            // Stores (multi-select; empty == all)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_stores))
            FilterChipRow {
                FilterChip(
                    selected = selectedShops.isEmpty(),
                    onClick = onClearShops,
                    label = { Text(stringResource(Res.string.deals_filter_all_stores)) },
                )
                stores.forEach { store ->
                    FilterChip(
                        selected = store.storeID in selectedShops,
                        onClick = { onToggleShop(store.storeID) },
                        label = { Text(store.storeName) },
                    )
                }
            }

            HorizontalDivider()

            // Minimum discount (single-select; "Any" clears)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_discount))
            FilterChipRow {
                FilterChip(selected = filter.minCutPercent == null, onClick = { onSetMinCut(null) }, label = { Text(anyLabel) })
                CUT_TIERS.forEach { tier ->
                    FilterChip(
                        selected = filter.minCutPercent == tier,
                        onClick = { onSetMinCut(tier) },
                        label = { Text(stringResource(Res.string.deals_filter_discount_tier, tier)) },
                    )
                }
            }

            HorizontalDivider()

            // Maximum price (single-select; "Any" clears, "Free" == max 0)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_price))
            FilterChipRow {
                FilterChip(selected = filter.maxPrice == null, onClick = { onSetMaxPrice(null) }, label = { Text(anyLabel) })
                FilterChip(
                    selected = filter.maxPrice == 0.0,
                    onClick = { onSetMaxPrice(0.0) },
                    label = { Text(stringResource(Res.string.deals_filter_price_free)) },
                )
                priceTiers(priceCurrency).forEach { tier ->
                    FilterChip(
                        selected = filter.maxPrice == tier.toDouble(),
                        onClick = { onSetMaxPrice(tier.toDouble()) },
                        label = { Text(stringResource(Res.string.deals_filter_price_under, priceTierLabel(tier, priceCurrency))) },
                    )
                }
            }

            HorizontalDivider()

            // Type (multi-select; empty == all)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_type))
            FilterChipRow {
                ProductType.entries.forEach { type ->
                    FilterChip(
                        selected = type in filter.types,
                        onClick = { onToggleType(type) },
                        label = { Text(stringResource(type.labelRes())) },
                    )
                }
            }

            HorizontalDivider()

            // Deal type / flag (single-select)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_flag))
            FilterChipRow {
                FilterChip(selected = filter.flag == null, onClick = { onSetFlag(null) }, label = { Text(anyLabel) })
                DealFlag.entries.forEach { flag ->
                    FilterChip(
                        selected = filter.flag == flag,
                        onClick = { onSetFlag(flag) },
                        label = { Text(stringResource(flag.labelRes())) },
                    )
                }
            }

            HorizontalDivider()

            // Minimum Steam rating (single-select)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_reviews))
            FilterChipRow {
                FilterChip(selected = filter.minSteamPercent == null, onClick = { onSetMinSteam(null) }, label = { Text(anyLabel) })
                STEAM_TIERS.forEach { tier ->
                    FilterChip(
                        selected = filter.minSteamPercent == tier,
                        onClick = { onSetMinSteam(tier) },
                        label = { Text(stringResource(Res.string.deals_filter_reviews_tier, tier)) },
                    )
                }
            }

            HorizontalDivider()

            // Release recency (single-select)
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_release))
            FilterChipRow {
                FilterChip(selected = filter.release == null, onClick = { onSetRelease(null) }, label = { Text(anyLabel) })
                ReleaseWindow.entries.forEach { window ->
                    FilterChip(
                        selected = filter.release == window,
                        onClick = { onSetRelease(window) },
                        label = { Text(stringResource(window.labelRes())) },
                    )
                }
            }

            HorizontalDivider()

            // DRM-free toggle
            FilterSectionTitle(stringResource(Res.string.deals_filter_section_drm))
            FilterToggleRow(
                label = stringResource(Res.string.deals_filter_drm_free_label),
                description = drmFreeCd,
                checked = filter.drmFree,
                onCheckedChange = onSetDrmFree,
            )
        }
    }}
}

@Composable
private fun FilterSectionTitle(text: String) {
    Text(text = text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterChipRow(content: @Composable FlowRowScope.() -> Unit) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        content = content,
    )
}

@Composable
private fun FilterToggleRow(
    label: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().wrapContentHeight()) {
        // Large text: with too little room beside the switch, the switch goes under the label.
        val stacked = maxWidth - FILTER_SWITCH_WIDTH < rememberTextWidth(label, LocalTextStyle.current) * FILTER_LABEL_AT
        val switch: @Composable () -> Unit = {
            Switch(
                modifier = Modifier.semantics { contentDescription = description },
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        }
        if (stacked) {
            Column {
                Text(text = label)
                switch()
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = label, modifier = Modifier.weight(1f))
                switch()
            }
        }
    }
}

private fun DealsSortField.labelRes(): StringResource = when (this) {
    DealsSortField.Hottest -> Res.string.deals_sort_hottest
    DealsSortField.Newest -> Res.string.deals_sort_newest
    DealsSortField.PriceCut -> Res.string.deals_sort_price_cut
    DealsSortField.Price -> Res.string.deals_sort_lowest_price
    DealsSortField.Expiry -> Res.string.deals_sort_expiring
    DealsSortField.ReleaseDate -> Res.string.deals_sort_release_date
    DealsSortField.Popular -> Res.string.deals_sort_popular
    DealsSortField.Waitlisted -> Res.string.deals_sort_waitlisted
    DealsSortField.Collected -> Res.string.deals_sort_collected
    DealsSortField.SteamPlayers -> Res.string.deals_sort_steam_players
    DealsSortField.SteamReviews -> Res.string.deals_sort_steam_reviews
    DealsSortField.SteamReviewsCount -> Res.string.deals_sort_steam_reviews_count
    DealsSortField.OpenCritic -> Res.string.deals_sort_opencritic
    DealsSortField.Metacritic -> Res.string.deals_sort_metacritic
    DealsSortField.MetacriticUser -> Res.string.deals_sort_metacritic_user
}

private fun DealsSortDirection.labelRes(): StringResource = when (this) {
    DealsSortDirection.Descending -> Res.string.deals_sort_direction_desc
    DealsSortDirection.Ascending -> Res.string.deals_sort_direction_asc
}

private fun ProductType.labelRes(): StringResource = when (this) {
    ProductType.Game -> Res.string.deals_filter_type_game
    ProductType.Dlc -> Res.string.deals_filter_type_dlc
    ProductType.Bundle -> Res.string.deals_filter_type_bundle
}

private fun DealFlag.labelRes(): StringResource = when (this) {
    DealFlag.NewLow -> Res.string.deals_filter_flag_new_low
    DealFlag.HistoricalLow -> Res.string.deals_filter_flag_historical_low
    DealFlag.ShopLow -> Res.string.deals_filter_flag_shop_low
}

private fun ReleaseWindow.labelRes(): StringResource = when (this) {
    ReleaseWindow.NewLast90 -> Res.string.deals_filter_release_new
    ReleaseWindow.ThisYear -> Res.string.deals_filter_release_this_year
    ReleaseWindow.TwoPlusYears -> Res.string.deals_filter_release_older
}

private val previewDeals = persistentListOf(
    PreviewDeal,
    PreviewDeal.copy(dealID = "deal-2", title = "Hollow Knight", salePriceDenominated = "$7.49", gameID = "222"),
    PreviewDeal.copy(dealID = "deal-3", title = "Stardew Valley", salePriceDenominated = "$8.99", gameID = "333"),
)

private val previewStores = persistentListOf(
    PreviewStore,
    PreviewStore.copy(storeID = 16, storeName = "Epic Games Store"),
    PreviewStore.copy(storeID = 35, storeName = "GOG"),
)

@Preview
@Composable
private fun DealsContent_Success_Preview() {
    GameDealsTheme {
        DealsContent(
            data = DealsScreenData(status = DealsScreenData.Status.DATA, deals = previewDeals),
            waitlistIds = persistentSetOf("222"),
            stores = previewStores,
            selectedShops = persistentSetOf(16),
            onSelectSortField = {},
            onLoadMore = {},
            onRetry = {},
            onPeekGame = { _, _, _ -> },
            onDismissPeek = {},
            onShare = {},
            goToWeb = { _, _ -> },
        )
    }
}

@Preview
@Composable
private fun DealsContent_Loading_Preview() {
    GameDealsTheme {
        DealsContent(
            data = DealsScreenData(status = DealsScreenData.Status.LOADING),
            waitlistIds = persistentSetOf(),
            onSelectSortField = {},
            onLoadMore = {},
            onRetry = {},
            onPeekGame = { _, _, _ -> },
            onDismissPeek = {},
            onShare = {},
            goToWeb = { _, _ -> },
        )
    }
}

@Preview
@Composable
private fun DealsContent_Wide_Preview() {
    GameDealsTheme {
        // Forces the tablet list-detail path deterministically (no real wide window needed); nothing
        // selected, so the detail pane shows the "Select a deal" placeholder.
        DealsContent(
            isWide = true,
            data = DealsScreenData(status = DealsScreenData.Status.DATA, deals = previewDeals),
            waitlistIds = persistentSetOf("222"),
            stores = previewStores,
            selectedShops = persistentSetOf(16),
            onSelectSortField = {},
            onLoadMore = {},
            onRetry = {},
            onPeekGame = { _, _, _ -> },
            onDismissPeek = {},
            onShare = {},
            goToWeb = { _, _ -> },
        )
    }
}

@Preview
@Composable
private fun DealsContent_Empty_Preview() {
    GameDealsTheme {
        DealsContent(
            data = DealsScreenData(status = DealsScreenData.Status.DATA, deals = persistentListOf()),
            waitlistIds = persistentSetOf(),
            onSelectSortField = {},
            onLoadMore = {},
            onRetry = {},
            onPeekGame = { _, _, _ -> },
            onDismissPeek = {},
            onShare = {},
            goToWeb = { _, _ -> },
        )
    }
}

/**
 * The Deals tab's "Works on my devices" switch (Steam Deck and Linux), with what it is doing: how many Unsupported
 * games it hides (and a way to show them), that only Mac deals are listed, or that ratings aren't loading so nothing is
 * hidden. Hidden while the feature is off, and for someone who only plays on a Windows PC: every deal works there. With no devices picked yet, turning it on opens the picker first.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DeviceFilterRow(state: DeviceFilterState, hiddenCount: Int) {
    val feature = LocalDeviceFeature.current
    if (!feature.enabled || (feature.myDevices.isNotEmpty() && feature.myDevices.counted().isEmpty())) return
    val repository = LocalDeviceRatings.current
    val scope = rememberCoroutineScope()
    var picking by rememberSaveable { mutableStateOf(false) }
    // A flow row: with large text the status line moves under the chip instead of being squeezed to one letter wide.
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(horizontal = GameDealsCustomTheme.spacing.medium),
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        FilterChip(
            selected = state.switchOn,
            onClick = {
                val on = !state.switchOn
                scope.launch { repository.setOnlyWorking(on) }
                if (on && feature.myDevices.isEmpty()) picking = true
            },
            label = { Text(stringResource(Res.string.deals_device_filter)) },
        )
        when {
            state.ratingsMissing -> Text(
                text = stringResource(Res.string.deals_device_not_loading),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f).politeLiveRegion(),
            )
            state.macOnly -> Text(
                text = stringResource(Res.string.deals_device_mac_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            state.active && hiddenCount > 0 -> Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = pluralStringResource(Res.plurals.deals_device_hidden, hiddenCount, hiddenCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f, fill = false),
                )
                TextButton(onClick = { scope.launch { repository.setOnlyWorking(false) } }) {
                    Text(stringResource(Res.string.deals_device_show_all))
                }
            }
        }
    }
    if (picking) {
        MyDevicesSheet(
            onDismiss = {
                picking = false
                // Closed without a device that counts (dismissed, "None of these", or only Windows PC): turn the switch back
                // off, or it stays lit while filtering nothing (Pixel test pass, 15 Dec 2026). Save has already stored its
                // choice by now.
                scope.launch { if (repository.getMyDevices().counted().isEmpty()) repository.setOnlyWorking(false) }
            },
        )
    }
}

private val FILTER_SWITCH_WIDTH = 64.dp

/** A filter switch's label stacks above it once it would need more than about two lines beside it. */
private const val FILTER_LABEL_AT = 0.5f

/** The filter buttons' icon, padding and gap (Material's outlined buttons). */
private val FILTER_BAR_CHROME = 140.dp
