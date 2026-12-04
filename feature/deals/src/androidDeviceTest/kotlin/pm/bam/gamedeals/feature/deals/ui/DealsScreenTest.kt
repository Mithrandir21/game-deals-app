package pm.bam.gamedeals.feature.deals.ui

import pm.bam.gamedeals.testing.largetext.assertTextFits
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.layout.ProvideWindowWidth
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import org.jetbrains.compose.resources.stringResource
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.navigation.SearchController
import pm.bam.gamedeals.common.ui.PreviewDeal
import pm.bam.gamedeals.common.ui.deal.GamePeekSheetData
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.DealsFilter
import pm.bam.gamedeals.domain.models.SavedSearch
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.feature.deals.generated.resources.Res
import pm.bam.gamedeals.feature.deals.generated.resources.deals_discover_by_tag
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_button
import pm.bam.gamedeals.feature.deals.generated.resources.deals_filter_sheet_title
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_empty_label
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_loading_error_msg
import pm.bam.gamedeals.feature.deals.generated.resources.deals_screen_loading_error_retry
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_loading_indicator
import pm.bam.gamedeals.feature.deals.generated.resources.deals_search_no_results_label
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.DealsScreenData
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.SearchResultsState
import pm.bam.gamedeals.testing.ANY_ARG
import pm.bam.gamedeals.testing.RecordedCalls0
import pm.bam.gamedeals.testing.RecordedCalls3

/**
 * Device UI coverage for the [DealsScreen] beyond the existing filter-sheet a11y test: the browse list
 * (render + tap-to-peek), the empty state, the filter/discover actions, and the reveal-on-search modes
 * (results + tap-to-peek, no-results, loading) — driven through a mocked [DealsViewModel].
 *
 * Uses createAndroidComposeRule<ComponentActivity> (not createComposeRule): the Deals screen has no top
 * bar (the app shell owns it), so states without focusable content otherwise trip
 * RootViewWithoutFocusException — same workaround as Home/WebView.
 */
class DealsScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val viewModel: DealsViewModel = mockk(relaxed = true)

    private lateinit var labels: Labels

    @Before
    fun setup() {
        every { viewModel.waitlistIds } returns MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
        every { viewModel.collectionIds } returns MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
        every { viewModel.ignoredIds } returns MutableStateFlow<ImmutableSet<String>>(persistentSetOf())
        every { viewModel.stores } returns MutableStateFlow<ImmutableList<Store>>(persistentListOf())
        every { viewModel.selectedShops } returns MutableStateFlow<ImmutableSet<Int>>(persistentSetOf())
        every { viewModel.filter } returns MutableStateFlow(DealsFilter())
        every { viewModel.searchQuery } returns MutableStateFlow("")
        // The relaxed mock returns a generic proxy for anything unstubbed, which the screen then casts
        // to ImmutableList — so every flow DealsScreen reads has to be stubbed, not just some.
        every { viewModel.recentSearches } returns MutableStateFlow<ImmutableList<String>>(persistentListOf())
        every { viewModel.savedSearches } returns MutableStateFlow<ImmutableList<SavedSearch>>(persistentListOf())
        every { viewModel.currentSearchSaved } returns MutableStateFlow(false)
        every { viewModel.searchResults } returns MutableStateFlow<SearchResultsState>(SearchResultsState.Idle)
        every { viewModel.gamePeek } returns MutableStateFlow<GamePeekSheetData?>(null)
        every { viewModel.discoverEnabled } returns MutableStateFlow(false)
        every { viewModel.events } returns MutableSharedFlow()
    }

    private fun setContent(goToDiscover: () -> Unit = {}, largeText: Boolean = false) {
        composeTestRule.setContent {
            labels = Labels.load()
            GameDealsTheme {
                LargeText(largeText) {
                    DealsScreen(
                        goToWeb = { _, _ -> },
                        goToGame = {},
                        goToDiscover = goToDiscover,
                        viewModel = viewModel,
                    )
                }
            }
        }
    }

    @Test
    fun at_200_percent_text_on_the_narrowest_width_the_list_fits() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(
                status = DealsScreenData.Status.DATA,
                deals = persistentListOf(PreviewDeal.copy(dealID = "d1", title = "Clair Obscur: Expedition 33", gameID = DEAL_GAME_ID)),
            )
        )

        setContent(largeText = true)

        composeTestRule.onNodeWithText("Clair Obscur: Expedition 33").assertIsDisplayed()
        composeTestRule.assertTextFits()
    }

    @Test
    fun browseListRendersDealAndPeeksOnTap() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(
                status = DealsScreenData.Status.DATA,
                deals = persistentListOf(PreviewDeal.copy(dealID = "d1", title = DEAL_TITLE, gameID = DEAL_GAME_ID)),
            )
        )

        setContent()

        composeTestRule.onNodeWithText(DEAL_TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(DEAL_TITLE).performClick()

        verify(exactly = 1) { viewModel.peekGame(DEAL_GAME_ID, DEAL_TITLE, any()) }
    }

    @Test
    fun wideLayoutRendersListAndPeeksOnTap() {
        // Force the tablet list-detail path; the list pane renders in both single- and dual-pane states,
        // so the row assertion is device-width-independent (the split itself is covered by the @Preview).
        val onPeekGame = RecordedCalls3<String, String, String?>()
        composeTestRule.setContent {
            GameDealsTheme {
                DealsContent(
                    isWide = true,
                    data = DealsScreenData(
                        status = DealsScreenData.Status.DATA,
                        deals = persistentListOf(PreviewDeal.copy(dealID = "d1", title = DEAL_TITLE, gameID = DEAL_GAME_ID)),
                    ),
                    waitlistIds = persistentSetOf(),
                    gamePeek = null,
                    onSelectSortField = {},
                    onLoadMore = {},
                    onRetry = {},
                    onPeekGame = onPeekGame,
                    onDismissPeek = {},
                    onShare = {},
                    goToWeb = { _, _ -> },
                )
            }
        }

        composeTestRule.onNodeWithText(DEAL_TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(DEAL_TITLE).performClick()

        onPeekGame.assertCalled(1, DEAL_GAME_ID, DEAL_TITLE, ANY_ARG)
    }

    @Test
    fun emptyBrowseStateShowsEmptyLabel() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(status = DealsScreenData.Status.DATA, deals = persistentListOf())
        )

        setContent()

        composeTestRule.onNodeWithText(labels.empty).assertIsDisplayed()
    }

    @Test
    fun aPageOfOnlyIgnoredGamesStillLoadsTheNextOne() {
        val ignored = PreviewDeal.copy(dealID = "d1", gameID = "ignored-game")
        every { viewModel.ignoredIds } returns MutableStateFlow<ImmutableSet<String>>(persistentSetOf("ignored-game"))
        val state = MutableStateFlow(DealsScreenData(status = DealsScreenData.Status.DATA, deals = persistentListOf(ignored), loadedCount = 1))
        every { viewModel.uiState } returns state

        setContent()
        composeTestRule.waitForIdle()
        verify(exactly = 1) { viewModel.loadNextPage() }

        // The next page held only ignored games too: nothing new on screen, but the feed moved on.
        state.value = state.value.copy(deals = persistentListOf(ignored, ignored.copy(dealID = "d2")), loadedCount = 2)
        composeTestRule.waitForIdle()

        verify(exactly = 2) { viewModel.loadNextPage() }
    }

    @Test
    fun anEmptyFeedKeepsSavedSearchesReachable() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(status = DealsScreenData.Status.DATA, deals = persistentListOf())
        )
        val saved = SavedSearch(name = SAVED_NAME, query = SAVED_NAME, filter = DealsFilter(), addedAtMs = 0L)
        every { viewModel.savedSearches } returns MutableStateFlow<ImmutableList<SavedSearch>>(persistentListOf(saved))

        setContent()

        composeTestRule.onNodeWithText(labels.empty).assertIsDisplayed()
        composeTestRule.onNodeWithText(SAVED_NAME).assertIsDisplayed().performClick()
        verify(exactly = 1) { viewModel.applySavedFilter(saved.filter) }
        SearchController.clear()
    }

    @Test
    fun aFailedFirstLoadSaysSoAndOffersRetry() {
        every { viewModel.uiState } returns MutableStateFlow(DealsScreenData(status = DealsScreenData.Status.ERROR))

        setContent()

        composeTestRule.onNodeWithText(labels.loadError).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.retry).performClick()

        verify(exactly = 1) { viewModel.retry() }
    }

    @Test
    fun filterButtonOpensFilterSheet() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(
                status = DealsScreenData.Status.DATA,
                deals = persistentListOf(PreviewDeal.copy(dealID = "d1", title = DEAL_TITLE, gameID = DEAL_GAME_ID)),
            )
        )

        setContent()

        composeTestRule.onNodeWithText(labels.filterButton).performClick()

        composeTestRule.onNodeWithText(labels.filterSheetTitle).assertIsDisplayed()
    }

    @Test
    fun discoverButtonDispatchesNavigation() {
        every { viewModel.uiState } returns MutableStateFlow(
            DealsScreenData(status = DealsScreenData.Status.DATA, deals = persistentListOf())
        )
        // The Discover entry point is feature-flagged off by default; enable it so the button renders.
        every { viewModel.discoverEnabled } returns MutableStateFlow(true)
        val goToDiscover = RecordedCalls0()

        setContent(goToDiscover = goToDiscover)

        composeTestRule.onNodeWithText(labels.discover).performClick()

        goToDiscover.assertCalled(1)
    }

    @Test
    fun searchResultsRenderAndPeekOnTap() {
        every { viewModel.searchQuery } returns MutableStateFlow("hades")
        every { viewModel.searchResults } returns MutableStateFlow(
            SearchResultsState.Results(
                persistentListOf(
                    GroupedSearchResult(
                        gameID = SEARCH_GAME_ID,
                        cheapestDeal = PreviewDeal.copy(dealID = "s1", title = SEARCH_TITLE, gameID = SEARCH_GAME_ID),
                        totalDealCount = 1,
                    ),
                )
            )
        )
        every { viewModel.uiState } returns MutableStateFlow(DealsScreenData(status = DealsScreenData.Status.DATA))

        setContent()

        composeTestRule.onNodeWithText(SEARCH_TITLE).assertIsDisplayed()
        composeTestRule.onNodeWithText(SEARCH_TITLE).performClick()

        verify(exactly = 1) { viewModel.peekGame(SEARCH_GAME_ID, SEARCH_TITLE, any()) }
    }

    @Test
    fun searchNoResultsShowsMessage() {
        every { viewModel.searchQuery } returns MutableStateFlow("zzzznotagame")
        every { viewModel.searchResults } returns MutableStateFlow<SearchResultsState>(SearchResultsState.NoResults)
        every { viewModel.uiState } returns MutableStateFlow(DealsScreenData(status = DealsScreenData.Status.DATA))

        setContent()

        composeTestRule.onNodeWithText(labels.searchNoResults).assertIsDisplayed()
    }

    @Test
    fun searchLoadingShowsSpinner() {
        every { viewModel.searchQuery } returns MutableStateFlow("hades")
        every { viewModel.searchResults } returns MutableStateFlow<SearchResultsState>(SearchResultsState.Loading)
        every { viewModel.uiState } returns MutableStateFlow(DealsScreenData(status = DealsScreenData.Status.DATA))

        setContent()

        composeTestRule.onNodeWithContentDescription(labels.searchLoading).assertIsDisplayed()
    }

    private data class Labels(
        val empty: String,
        val filterButton: String,
        val filterSheetTitle: String,
        val discover: String,
        val searchNoResults: String,
        val searchLoading: String,
        val loadError: String,
        val retry: String,
    ) {
        companion object {
            @Composable
            fun load(): Labels = Labels(
                empty = stringResource(Res.string.deals_screen_empty_label),
                filterButton = stringResource(Res.string.deals_filter_button),
                filterSheetTitle = stringResource(Res.string.deals_filter_sheet_title),
                discover = stringResource(Res.string.deals_discover_by_tag),
                searchNoResults = stringResource(Res.string.deals_search_no_results_label),
                searchLoading = stringResource(Res.string.deals_search_loading_indicator),
                loadError = stringResource(Res.string.deals_screen_loading_error_msg),
                retry = stringResource(Res.string.deals_screen_loading_error_retry),
            )
        }
    }

    private companion object {
        const val DEAL_TITLE = "No Man's Sky"
        const val DEAL_GAME_ID = "111"
        const val SEARCH_TITLE = "Hades"
        const val SEARCH_GAME_ID = "777"
        const val SAVED_NAME = "metroidvania"
    }
}

/** Large text and zoom: [content] at 200% text in the narrowest width when [on], unchanged otherwise. */
@Composable
private fun LargeText(on: Boolean, content: @Composable () -> Unit) {
    if (!on) return content()
    ProvideWindowWidth(LARGE_TEXT_WIDTH) {
        ProvideTextScale(LARGE_TEXT_FONT_SCALE) { Box(Modifier.width(LARGE_TEXT_WIDTH)) { content() } }
    }
}
