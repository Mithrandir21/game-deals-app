package pm.bam.gamedeals.feature.store.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.runs
import io.mockk.verify
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import org.jetbrains.compose.resources.stringResource
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.deal.GamePeekSheetData
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.Deal
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.feature.store.generated.resources.Res
import pm.bam.gamedeals.feature.store.generated.resources.store_screen_deal_row_description
import pm.bam.gamedeals.feature.store.generated.resources.store_screen_navigation_back_icon
import pm.bam.gamedeals.feature.store.ui.StoreViewModel.StoreScreenData

class StoreScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val deal: Deal = mockk()

    private val viewModel: StoreViewModel = mockk()

    private val storeId = 1

    private lateinit var screenSemantics: ScreenSemantics

    private var dealRowCd: String = ""

    private val dealsFailed = MutableStateFlow(false)

    @Before
    fun setup() {
        val dealId = "DealId"
        val dealTitle = "Title"
        val dealPrice = "Price"
        val dealThumb = "DealThumbnail"
        every { deal.dealID } returns dealId
        every { deal.storeID } returns storeId
        every { deal.gameID } returns "1"
        every { deal.title } returns dealTitle
        every { deal.salePriceDenominated } returns dealPrice
        every { deal.normalPriceDenominated } returns "NormalPrice"
        every { deal.savings } returns 25.0
        every { deal.hasVoucher } returns false
        every { deal.isNewHistoricalLow } returns false
        every { deal.isStoreLow } returns false
        every { deal.isLowestEver } returns false
        every { deal.platforms } returns CopyPlatforms.Unknown
        every { deal.artwork } returns GameArtwork(banner300 = dealThumb)
        val deals: StateFlow<ImmutableList<Deal>> = MutableStateFlow(persistentListOf(deal))
        val gamePeek: StateFlow<GamePeekSheetData?> = MutableStateFlow(null)
        val uiState: StateFlow<StoreScreenData> = MutableStateFlow(StoreScreenData.Loading)
        val emptyIds: StateFlow<ImmutableSet<String>> = MutableStateFlow(persistentSetOf())

        every { viewModel.deals } returns deals
        every { viewModel.gamePeek } returns gamePeek
        every { viewModel.uiState } returns uiState
        every { viewModel.waitlistIds } returns emptyIds
        every { viewModel.collectionIds } returns emptyIds
        every { viewModel.ignoredIds } returns emptyIds
        every { viewModel.dealsFailed } returns dealsFailed
        every { viewModel.events } returns MutableSharedFlow<StoreViewModel.StoreUiEvent>().asSharedFlow()
    }

    private fun setupCompose(
        onBack: () -> Unit = {},
        goToWeb: (String, String) -> Unit = { _, _ -> },
    ) {
        composeTestRule.setContent {
            screenSemantics = ScreenSemantics.load()
            dealRowCd = ScreenSemantics.dealRowCd(deal.title, deal.salePriceDenominated)
            GameDealsTheme {
                StoreScreen(
                    onBack = onBack,
                    goToWeb = goToWeb,
                    goToGame = {},
                    viewModel = viewModel,
                )
            }
        }
    }

    @Test
    fun loadSingleDeal() {
        setupCompose()

        composeTestRule.onNode(hasContentDescription(dealRowCd) and hasRole(Role.Button))
            .assertIsDisplayed()

        verify(exactly = 1) { viewModel.deals }
        verify(exactly = 1) { viewModel.gamePeek }
        verify(exactly = 1) { viewModel.uiState }
    }

    @Test
    fun peekGame() {
        every { viewModel.peekGame(any(), any(), any()) } just runs

        setupCompose()

        composeTestRule.onNode(hasContentDescription(dealRowCd) and hasRole(Role.Button))
            .performClick()

        verify(exactly = 1) { viewModel.deals }
        verify(exactly = 1) { viewModel.gamePeek }
        verify(exactly = 1) { viewModel.uiState }
        verify(exactly = 1) { viewModel.peekGame(any(), any(), any()) }
    }

    @Test
    fun loadStoreDetails() {
        val name = "StoreName"
        val store: Store = mockk {
            every { images } returns mockk {
                every { banner } returns "Store Banner"
            }
            every { storeName } returns name
        }

        val uiState: StateFlow<StoreScreenData> = MutableStateFlow(StoreScreenData.Data(store))

        every { viewModel.uiState } returns uiState

        setupCompose()

        composeTestRule.onNodeWithText(name)
            .assertIsDisplayed()


        verify(exactly = 1) { viewModel.deals }
        verify(exactly = 1) { viewModel.gamePeek }
        verify(exactly = 1) { viewModel.uiState }
    }

    @Test
    fun failedDealsOfferRetry() {
        val store: Store = mockk {
            every { images } returns mockk {
                every { banner } returns "Store Banner"
            }
            every { storeName } returns "StoreName"
        }
        every { viewModel.uiState } returns MutableStateFlow(StoreScreenData.Data(store))
        every { viewModel.retry() } just runs
        dealsFailed.value = true

        setupCompose()

        // The store loaded but its deals didn't: the screen says so and offers Retry instead of showing an empty store.
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Retry").fetchSemanticsNodes().isNotEmpty() }
        composeTestRule.onNodeWithText("Retry").performClick()

        verify(exactly = 1) { viewModel.retry() }
    }

    @Test
    fun onBackActioned() {
        val onBack: () -> Unit = mockk()

        every { onBack.invoke() } just runs

        setupCompose(onBack = onBack)

        composeTestRule.onNodeWithContentDescription(screenSemantics.back)
            .performClick()

        verify(exactly = 1) { viewModel.deals }
        verify(exactly = 1) { viewModel.gamePeek }
        verify(exactly = 1) { viewModel.uiState }
        verify(exactly = 1) { onBack.invoke() }
    }

    private fun hasRole(role: Role): SemanticsMatcher =
        SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

    private data class ScreenSemantics(
        val back: String,
    ) {
        companion object {
            @Composable
            fun load(): ScreenSemantics = ScreenSemantics(
                back = stringResource(Res.string.store_screen_navigation_back_icon),
            )

            @Composable
            fun dealRowCd(title: String, price: String): String =
                stringResource(Res.string.store_screen_deal_row_description, title, price)
        }
    }
}
