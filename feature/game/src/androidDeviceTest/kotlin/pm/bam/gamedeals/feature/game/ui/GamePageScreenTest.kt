package pm.bam.gamedeals.feature.game.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.performTouchInput
import pm.bam.gamedeals.testing.largetext.assertTextFits
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.layout.ProvideWindowWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jetbrains.compose.resources.stringResource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.koin.compose.KoinApplication
import org.koin.dsl.module
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.GameDetails
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.repositories.notes.NoteState
import pm.bam.gamedeals.feature.game.generated.resources.Res
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_message
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_search_button
import pm.bam.gamedeals.feature.game.generated.resources.game_page_section_error
import pm.bam.gamedeals.feature.game.generated.resources.game_page_stats_empty
import pm.bam.gamedeals.feature.game.generated.resources.game_page_tab_community
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_actions_need_itad
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_collection_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_data_loading_error_msg
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_data_loading_error_retry
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_favourite_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_ignore_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_loading_indicator
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_more_actions
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_navigation_back_button
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_note_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_note_load_failed
import pm.bam.gamedeals.feature.game.ui.GamePageViewModel.GamePageData
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.testing.RecordedCalls0
import pm.bam.gamedeals.testing.RecordedCalls1

/**
 * Device UI coverage for the unified [GamePageScreen] (epic #291), expanded from the original title-only
 * smoke test to also cover the loading/error/no-match states and the toolbar actions (back, waitlist,
 * collection, ignore) — each asserted against a mocked [GamePageViewModel].
 */
class GamePageScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val viewModel: GamePageViewModel = mockk(relaxed = true)
    private val onBack = RecordedCalls0()
    private val onSearchByTitle = RecordedCalls1<String>()

    private lateinit var labels: Labels

    @Before
    fun setup() {
        every { viewModel.isWaitlisted } returns MutableStateFlow(false)
        every { viewModel.isCollected } returns MutableStateFlow(false)
        every { viewModel.isIgnored } returns MutableStateFlow(false)
        every { viewModel.note } returns MutableStateFlow(null)
        every { viewModel.noteState } returns MutableStateFlow<NoteState>(NoteState.Known(null))
        every { viewModel.followedFranchiseIds } returns MutableStateFlow(emptySet())
        every { viewModel.events } returns MutableSharedFlow<GamePageViewModel.GameUiEvent>().asSharedFlow()
    }

    private fun dataState(title: String = TITLE, gameId: String? = "g1") = GamePageData.Data(
        title = title,
        gameId = gameId,
        deals = SectionState.Loaded(
            GameDetails(
                info = GameDetails.GameInfo(title = title, steamAppID = null, artwork = GameArtwork(banner300 = "t")),
                cheapestPriceEver = GameDetails.GameCheapestPriceEver(priceValue = 0.0, priceDenominated = "$0", date = "2026-01-01"),
                deals = persistentListOf(),
            )
        ),
    )

    private fun setContent(state: GamePageData) {
        every { viewModel.uiState } returns MutableStateFlow(state)
        composeTestRule.setContent {
            labels = Labels.load()
            GameDealsTheme {
                GamePageScreen(
                    onBack = onBack,
                    goToWeb = { _, _ -> },
                    onSearchDealsByTitle = onSearchByTitle,
                    viewModel = viewModel,
                )
            }
        }
    }

    @Test
    fun a_long_store_name_is_never_cut_short_on_a_narrow_phone() {
        // Found by Test Lab's crawler on a Galaxy A16: "GreenManGaming" broke mid-word onto a second line.
        val store = Store(storeID = 36, storeName = "GreenManGaming", isActive = true, images = Store.StoreImages("", "", ""))
        val deal = GameDetails.GameDeal(
            storeID = 36, dealID = "d", priceValue = 17.21, priceDenominated = "$17.21",
            retailPriceValue = 29.99, retailPriceDenominated = "$29.99", savings = 43,
        )
        every { viewModel.uiState } returns MutableStateFlow(dataState().copy(dealDetails = persistentListOf(StoreDealPair(store, deal))))
        composeTestRule.setContent {
            // The store row records click-throughs.
            KoinApplication(application = { modules(module { single<Analytics> { mockk(relaxed = true) } }) }) {
                GameDealsTheme {
                    Box(Modifier.width(360.dp)) {
                        GamePageScreen(onBack = onBack, goToWeb = { _, _ -> }, onSearchDealsByTitle = onSearchByTitle, viewModel = viewModel)
                    }
                }
            }
        }

        // One line, shrunk a little if needed. Where even 70% doesn't fit (OPPO's wider font, found in Test Lab), the name
        // breaks between its parts ("GreenMan" / "Gaming", with invisible break points; read whole as its description).
        val layouts = mutableListOf<TextLayoutResult>()
        composeTestRule.onNode(hasText("GreenManGaming") or hasContentDescription("GreenManGaming"), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        val layout = layouts.single()
        val shown = layout.layoutInput.text.text
        for (line in 0 until layout.lineCount) {
            // Cut short = ended in "…" or drawn past its box. (The layout's own overflow flag reports a few pixels of
            // overflow for a shrunk font even when the drawn line fits, so the drawn line is measured instead.)
            assertFalse("the name is cut short", layout.isLineEllipsized(line))
            assertTrue("the name is cut short", layout.getLineRight(line) - layout.getLineLeft(line) <= layout.size.width + 1f)
            if (line < layout.lineCount - 1) {
                assertEquals("the name breaks inside a part: $shown", '\u200B', shown[layout.getLineEnd(line) - 1])
            }
        }
    }

    private fun setLargeTextContent() {
        val store = Store(storeID = 36, storeName = "GreenManGaming", isActive = true, images = Store.StoreImages("", "", ""))
        val deal = GameDetails.GameDeal(
            storeID = 36, dealID = "d", priceValue = 38.99, priceDenominated = "$38.99",
            retailPriceValue = 49.99, retailPriceDenominated = "$49.99", savings = 22,
        )
        every { viewModel.uiState } returns MutableStateFlow(
            dataState(title = LONG_TITLE).copy(dealDetails = persistentListOf(StoreDealPair(store, deal)))
        )
        composeTestRule.setContent {
            labels = Labels.load()
            KoinApplication(application = { modules(module { single<Analytics> { mockk(relaxed = true) } }) }) {
                GameDealsTheme {
                    ProvideWindowWidth(LARGE_TEXT_WIDTH) {
                        ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                            Box(Modifier.width(LARGE_TEXT_WIDTH).height(LARGE_TEXT_HEIGHT)) {
                                GamePageScreen(onBack = onBack, goToWeb = { _, _ -> }, onSearchDealsByTitle = onSearchByTitle, viewModel = viewModel)
                            }
                        }
                    }
                }
            }
        }
    }

    @Test
    fun at_200_percent_text_on_the_narrowest_width_the_page_fits() {
        setLargeTextContent()

        composeTestRule.assertTextFits()
    }

    @Test
    fun at_200_percent_text_dragging_the_header_brings_the_tabs_into_view() {
        // With very large text and zoom the header is taller than the screen; drags on it must still scroll.
        setLargeTextContent()

        composeTestRule.onAllNodesWithText(LONG_TITLE, useUnmergedTree = true)[1].performTouchInput { swipeUp() }
        composeTestRule.onAllNodesWithText(LONG_TITLE, useUnmergedTree = true)[1].performTouchInput { swipeUp() }

        composeTestRule.onNodeWithText("Deal").assertIsDisplayed()
    }

    @Test
    fun at_200_percent_text_collection_and_note_move_into_the_menu() {
        setLargeTextContent()

        composeTestRule.onNodeWithContentDescription(labels.collectionAdd).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription(labels.moreActions).performClick()
        composeTestRule.onNodeWithText(labels.collectionAdd).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.noteAdd).assertIsDisplayed()
    }

    @Test
    fun rendersTitleInDataState() {
        setContent(dataState())

        // The title appears in the app bar and the hero; assert at least one is shown.
        composeTestRule.onAllNodesWithText(TITLE).onFirst().assertIsDisplayed()
    }

    @Test
    fun loadingStateShowsSpinner() {
        setContent(GamePageData.Loading)

        composeTestRule.onNodeWithContentDescription(labels.loading).assertIsDisplayed()
    }

    @Test
    fun errorStateShowsSnackbarMessage() {
        setContent(GamePageData.Error)

        composeTestRule.onNodeWithText(labels.errorMsg).assertIsDisplayed()
    }

    @Test
    fun backIconDispatchesOnBack() {
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.back).performClick()

        onBack.assertCalled(1)
    }

    @Test
    fun waitlistActionDispatchesToggle() {
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.waitlistAdd).performClick()

        verify(exactly = 1) { viewModel.toggleWaitlist() }
    }

    @Test
    fun withoutAnItadMatchTheActionsSayWhyInsteadOfActing() {
        setContent(dataState(gameId = null))

        composeTestRule.onNodeWithContentDescription(labels.waitlistAdd).performClick()

        composeTestRule.onNodeWithText(labels.needsItad).assertIsDisplayed()
        verify(exactly = 0) { viewModel.toggleWaitlist() }
    }

    @Test
    fun theNoteEditorWaitsForTheNoteToLoad() {
        every { viewModel.noteState } returns MutableStateFlow<NoteState>(NoteState.Loading)
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.noteAdd).assertIsNotEnabled()
    }

    @Test
    fun aNoteThatCouldNotLoadOffersARetryInsteadOfAnEmptyEditor() {
        every { viewModel.noteState } returns MutableStateFlow<NoteState>(NoteState.Unavailable)
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.noteAdd).performClick()
        composeTestRule.onNodeWithText(labels.noteLoadFailed).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.retry).performClick()

        verify(exactly = 1) { viewModel.retryNote() }
    }

    @Test
    fun collectionActionDispatchesToggle() {
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.collectionAdd).performClick()

        verify(exactly = 1) { viewModel.toggleCollection() }
    }

    @Test
    fun overflowIgnoreDispatchesToggle() {
        setContent(dataState())

        composeTestRule.onNodeWithContentDescription(labels.moreActions).performClick()
        composeTestRule.onNodeWithText(labels.ignoreAdd).performClick()

        verify(exactly = 1) { viewModel.toggleIgnore() }
    }

    @Test
    fun notFoundStateSaysSoOffersBackAndNothingToRetryOrSave() {
        setContent(GamePageData.NotFound)

        composeTestRule.onNodeWithText("Game not found").assertIsDisplayed()
        composeTestRule.onNodeWithText("This game isn't on IsThereAnyDeal any more", substring = true).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.errorMsg).assertDoesNotExist()
        composeTestRule.onNodeWithContentDescription("Add to waitlist").assertDoesNotExist()

        composeTestRule.onNodeWithText("Go back").performClick()
        onBack.assertCalled(1)
    }

    @Test
    fun noMatchStateShowsMessageAndSearches() {
        setContent(GamePageData.NoMatch(TITLE))

        composeTestRule.onNodeWithText(labels.searchButton).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.searchButton).performClick()

        onSearchByTitle.assertCalled(1, TITLE)
    }

    @Test
    fun communityTabShowsEmptyMessageWhenNoMeta() {
        // Default dataState has no game meta (gameMeta = Loaded(null)) and no IGDB ratings → Community is empty.
        setContent(dataState())

        composeTestRule.onNodeWithText(labels.communityTab).performClick()

        composeTestRule.onNodeWithText(labels.statsEmpty).assertIsDisplayed()
    }

    @Test
    fun communityTabErrorShowsRetryAndDispatches() {
        setContent(dataState().copy(gameMeta = SectionState.Error))

        composeTestRule.onNodeWithText(labels.communityTab).performClick()

        composeTestRule.onNodeWithText(labels.sectionError).assertIsDisplayed()
        composeTestRule.onNodeWithText(labels.retry).performClick()

        verify(exactly = 1) { viewModel.retryGameMeta() }
    }

    private data class Labels(
        val loading: String,
        val errorMsg: String,
        val back: String,
        val waitlistAdd: String,
        val collectionAdd: String,
        val moreActions: String,
        val ignoreAdd: String,
        val searchButton: String,
        val noMatchMessage: String,
        val communityTab: String,
        val statsEmpty: String,
        val sectionError: String,
        val retry: String,
        val needsItad: String,
        val noteAdd: String,
        val noteLoadFailed: String,
    ) {
        companion object {
            @Composable
            fun load(): Labels = Labels(
                loading = stringResource(Res.string.game_screen_loading_indicator),
                errorMsg = stringResource(Res.string.game_screen_data_loading_error_msg),
                back = stringResource(Res.string.game_screen_navigation_back_button),
                waitlistAdd = stringResource(Res.string.game_screen_favourite_add_action),
                collectionAdd = stringResource(Res.string.game_screen_collection_add_action),
                moreActions = stringResource(Res.string.game_screen_more_actions),
                ignoreAdd = stringResource(Res.string.game_screen_ignore_add_action),
                searchButton = stringResource(Res.string.game_details_no_match_search_button),
                noMatchMessage = stringResource(Res.string.game_details_no_match_message, TITLE),
                communityTab = stringResource(Res.string.game_page_tab_community),
                statsEmpty = stringResource(Res.string.game_page_stats_empty),
                sectionError = stringResource(Res.string.game_page_section_error),
                retry = stringResource(Res.string.game_screen_data_loading_error_retry),
                needsItad = stringResource(Res.string.game_screen_actions_need_itad),
                noteAdd = stringResource(Res.string.game_screen_note_add_action),
                noteLoadFailed = stringResource(Res.string.game_screen_note_load_failed),
            )
        }
    }

    private companion object {
        const val TITLE = "Halo Infinite"
const val LONG_TITLE = "Clair Obscur: Expedition 33"
private val LARGE_TEXT_HEIGHT = 600.dp
    }
}
