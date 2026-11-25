package pm.bam.gamedeals.feature.account.ui

import androidx.compose.runtime.Composable
import pm.bam.gamedeals.testing.RecordedCalls0
import pm.bam.gamedeals.testing.RecordedCalls1
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jetbrains.compose.resources.stringResource
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.deal.GamePeekSheetData
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.feature.account.generated.resources.Res
import pm.bam.gamedeals.feature.account.generated.resources.account_collection_empty
import pm.bam.gamedeals.feature.account.generated.resources.account_list_loading
import pm.bam.gamedeals.feature.account.generated.resources.account_navigation_back
import pm.bam.gamedeals.feature.account.generated.resources.account_waitlist_empty
import pm.bam.gamedeals.feature.account.generated.resources.waitlist_share
import pm.bam.gamedeals.feature.account.generated.resources.waitlist_share_button

/**
 * Device UI coverage for the library list screens ([WaitlistListScreen] + [CollectionListScreen], which
 * share LibraryScaffold): loading/empty/data states, the back interaction, and the row-tap that opens the
 * shared game-centric peek sheet (verified via the mocked [GamePeekDelegate]). Driven through mocked
 * [WaitlistListViewModel] / [CollectionListViewModel].
 */
class LibraryListScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val waitlistViewModel: WaitlistListViewModel = mockk(relaxed = true)
    private val collectionViewModel: CollectionListViewModel = mockk(relaxed = true)
    // The screens read viewModel.peek (a concrete property) and a row tap calls peek.peek(...); a relaxed
    // mock returns relaxed StateFlows the sheet host can collect, and lets us verify the open.
    private val peek: GamePeekDelegate = mockk(relaxed = true)
    private val onBack = RecordedCalls0()
    private val goToGame = RecordedCalls1<String>()
    private val goToWeb = RecordedCalls1<String>()

    private lateinit var labels: Labels

    // The peek delegate's flows are collected by LibraryListScreen's sheet host. A relaxed mock hands back
    // proxies that fail the erasure checkcast (e.g. to GamePeekSheetData), so stub them with real values.
    @Before
    fun setup() {
        every { peek.data } returns MutableStateFlow<GamePeekSheetData?>(null)
        every { peek.waitlistIds } returns MutableStateFlow(persistentSetOf())
        every { peek.collectionIds } returns MutableStateFlow(persistentSetOf())
        every { peek.ignoredIds } returns MutableStateFlow(persistentSetOf())
        every { peek.events } returns MutableSharedFlow<GamePeekEvent>().asSharedFlow()
    }

    private fun waitlistRow() = WaitlistRowUi(
        gameId = GAME_ID, title = GAME_TITLE, imageUrl = null, addedEpochMs = null,
        salePrice = null, regularPrice = null, discountPercent = 0, storeName = null, storeIconUrl = null,
        hasVoucher = false, isNewHistoricalLow = false, isStoreLow = false, isAtHistoricalLow = false,
        bestPriceValue = null,
    )

    private fun collectionRow() = CollectionRowUi(
        gameId = GAME_ID, title = GAME_TITLE, imageUrl = null, addedEpochMs = null, type = "game",
    )

    private fun setWaitlist(state: WaitlistUiState) {
        every { waitlistViewModel.peek } returns peek
        every { waitlistViewModel.uiState } returns MutableStateFlow(state)
        every { waitlistViewModel.events } returns MutableSharedFlow<WaitlistEvent>().asSharedFlow()
        composeTestRule.setContent {
            labels = Labels.load()
            GameDealsTheme {
                WaitlistListScreen(onBack = onBack, goToGame = goToGame, goToWeb = goToWeb, viewModel = waitlistViewModel)
            }
        }
    }

    private fun setCollection(state: CollectionUiState) {
        every { collectionViewModel.peek } returns peek
        every { collectionViewModel.uiState } returns MutableStateFlow(state)
        composeTestRule.setContent {
            labels = Labels.load()
            GameDealsTheme {
                CollectionListScreen(onBack = onBack, goToGame = goToGame, goToWeb = goToWeb, viewModel = collectionViewModel)
            }
        }
    }

    @Test
    fun waitlistLoadingShowsSpinner() {
        setWaitlist(WaitlistUiState(loading = true))

        composeTestRule.onNodeWithContentDescription(labels.loading).assertIsDisplayed()
    }

    @Test
    fun waitlistEmptyShowsMessage() {
        setWaitlist(WaitlistUiState(loading = false))

        composeTestRule.onNodeWithText(labels.waitlistEmpty).assertIsDisplayed()
    }

    @Test
    fun waitlistRowTapOpensPeek() {
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(waitlistRow())))

        composeTestRule.onNodeWithText(GAME_TITLE).performClick()

        verify(exactly = 1) { peek.peek(GAME_ID, GAME_TITLE, null) }
    }

    @Test
    fun theShareButtonShowsWhenTheWaitlistCanBeSharedAndOpensThePicker() {
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(waitlistRow()), shareEnabled = true))

        composeTestRule.onNodeWithContentDescription(labels.share).performClick()

        verify(exactly = 1) { waitlistViewModel.openSharePicker() }
    }

    @Test
    fun noShareButtonWhenShareLinksAreOff() {
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(waitlistRow()), shareEnabled = false))

        composeTestRule.onAllNodesWithContentDescription(labels.share).assertCountEquals(0)
    }

    @Test
    fun thePickerListsTheWaitlistAndPicksARowOnTap() {
        setWaitlist(
            WaitlistUiState(loading = false, rows = persistentListOf(waitlistRow()), shareEnabled = true, sharePicked = persistentListOf()),
        )

        composeTestRule.onNodeWithText(labels.shareButton).assertIsDisplayed()
        // The sheet's row is the checkbox toggle; the list row behind the sheet has the same title.
        composeTestRule.onNode(hasText(GAME_TITLE) and isToggleable()).performClick()

        verify(exactly = 1) { waitlistViewModel.toggleSharePick(GAME_ID) }
    }

    @Test
    fun aWaitlistedGameAtItsAllTimeLowShowsH() {
        val atLow = waitlistRow().copy(salePrice = "$4.99", regularPrice = "$19.99", discountPercent = 75, storeName = "Steam", isAtHistoricalLow = true, bestPriceValue = 4.99)
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(atLow)))

        composeTestRule.onNodeWithText("H", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("N", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun aWaitlistedGameAtANewLowShowsOnlyN() {
        val newLow = waitlistRow().copy(
            salePrice = "$3.99", regularPrice = "$19.99", discountPercent = 80, storeName = "Steam",
            isNewHistoricalLow = true, isAtHistoricalLow = true, bestPriceValue = 3.99,
        )
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(newLow)))

        composeTestRule.onNodeWithText("N", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onAllNodesWithText("H", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun waitlistBackDispatchesOnBack() {
        setWaitlist(WaitlistUiState(loading = false, rows = persistentListOf(waitlistRow())))

        composeTestRule.onNodeWithContentDescription(labels.back).performClick()

        onBack.assertCalled(1)
    }

    @Test
    fun collectionEmptyShowsMessage() {
        setCollection(CollectionUiState(loading = false))

        composeTestRule.onNodeWithText(labels.collectionEmpty).assertIsDisplayed()
    }

    @Test
    fun collectionRowTapOpensPeek() {
        setCollection(CollectionUiState(loading = false, rows = persistentListOf(collectionRow())))

        composeTestRule.onNodeWithText(GAME_TITLE).performClick()

        verify(exactly = 1) { peek.peek(GAME_ID, GAME_TITLE, null) }
    }

    private data class Labels(
        val loading: String,
        val waitlistEmpty: String,
        val collectionEmpty: String,
        val back: String,
        val share: String,
        val shareButton: String,
    ) {
        companion object {
            @Composable
            fun load(): Labels = Labels(
                loading = stringResource(Res.string.account_list_loading),
                waitlistEmpty = stringResource(Res.string.account_waitlist_empty),
                collectionEmpty = stringResource(Res.string.account_collection_empty),
                back = stringResource(Res.string.account_navigation_back),
                share = stringResource(Res.string.waitlist_share),
                shareButton = stringResource(Res.string.waitlist_share_button),
            )
        }
    }

    private companion object {
        const val GAME_ID = "g1"
        const val GAME_TITLE = "Hades"
    }
}
