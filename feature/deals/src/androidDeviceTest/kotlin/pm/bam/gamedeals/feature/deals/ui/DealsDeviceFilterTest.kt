package pm.bam.gamedeals.feature.deals.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.PreviewDeal
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.ProvideDeviceFeature
import pm.bam.gamedeals.common.ui.devices.rememberDeviceFilter
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.testing.FakeDeviceRatingsRepository
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.DealsScreenData

// Steam Deck and Linux: the Deals tab's "Works on my devices" switch when no devices are picked yet.
class DealsDeviceFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val repository = FakeDeviceRatingsRepository()

    private fun show() {
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalDeviceRatings provides repository) {
                    ProvideDeviceFeature {
                        val state = rememberDeviceFilter(emptyList(), emptyMap())
                        DeviceFilterRow(state = state, hiddenCount = state.hidden.size)
                    }
                }
            }
        }
    }

    // Pixel test pass, 15 Dec 2026: closing the picker without a device left the switch lit, filtering nothing.
    @Test
    fun closing_the_picker_without_a_device_turns_the_switch_back_off() {
        show()
        composeTestRule.onNodeWithText("Works on my devices").performClick()
        composeTestRule.onNodeWithText("Where do you play?").assertExists()

        Espresso.pressBack()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Where do you play?").assertDoesNotExist()
        composeTestRule.waitUntil(5_000) { !repository.onlyWorking.value }
        assertFalse(repository.onlyWorking.value)
    }

    @Test
    fun picking_a_device_keeps_the_switch_on() {
        show()
        composeTestRule.onNodeWithText("Works on my devices").performClick()
        composeTestRule.onNodeWithText("Steam Deck").performClick()
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()
        composeTestRule.waitUntil(5_000) { repository.devices.value.isNotEmpty() }
        composeTestRule.waitUntil(5_000) { composeTestRule.onAllNodesWithText("Where do you play?").fetchSemanticsNodes().isEmpty() }

        assertEquals(setOf(PlayDevice.SteamDeck), repository.devices.value)
        assertTrue(repository.onlyWorking.value)
    }

    // Every deal runs on Windows, so there is nothing to switch.
    @Test
    fun the_switch_is_gone_for_someone_who_only_plays_on_a_windows_pc() {
        repository.devices.value = setOf(PlayDevice.WindowsPc)
        show()
        composeTestRule.onNodeWithText("Works on my devices").assertDoesNotExist()

        repository.devices.value = setOf(PlayDevice.WindowsPc, PlayDevice.SteamDeck)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Works on my devices").assertExists()
    }

    @Test
    fun picking_only_windows_from_the_switch_turns_it_back_off() {
        show()
        composeTestRule.onNodeWithText("Works on my devices").performClick()
        composeTestRule.onNodeWithText("Windows PC").performClick()
        composeTestRule.onNodeWithText("Save").performScrollTo().performClick()

        composeTestRule.waitUntil(5_000) { repository.devices.value == setOf(PlayDevice.WindowsPc) && !repository.onlyWorking.value }
    }

    @Test
    fun for_mac_alone_the_row_says_only_mac_deals_are_listed_and_nothing_is_hidden_here() {
        repository.devices.value = setOf(PlayDevice.Mac)
        repository.onlyWorking.value = true
        repository.known = (1..30).associate {
            "g$it" to DeviceRatings(DeviceRating.Unsupported, DeviceRating.Unsupported, DeviceRating.Unsupported, DeviceRating.NotTested)
        }
        showDeals({ page(30) }) {}

        composeTestRule.onNodeWithText("Only deals listed for Mac.").assertExists()
        composeTestRule.onNodeWithText("Show all").assertDoesNotExist()
        composeTestRule.onNodeWithText("Game 1").assertExists()
    }

    // Device test pass, 17 Dec 2026: with the switch on, a page whose games are all Unsupported adds no rows, so the
    // next page has to load by itself, and again for each such page, or the list sits empty. Thirty rows are well
    // past the load-more point, so with the switch off nothing loads.
    @Test
    fun pages_whose_games_are_all_hidden_load_the_next_page_by_themselves() {
        repository.devices.value = setOf(PlayDevice.SteamDeck)
        repository.onlyWorking.value = true
        val unsupported = DeviceRatings(DeviceRating.Unsupported, DeviceRating.Unsupported, DeviceRating.NotTested, DeviceRating.NotTested)
        repository.known = (1..60).associate { "g$it" to unsupported }
        var loads = 0
        var data by mutableStateOf(page(30))
        showDeals({ data }) { loads++ }

        composeTestRule.waitUntil(5_000) { loads == 1 }
        data = page(60)
        composeTestRule.waitUntil(5_000) { loads == 2 }
        composeTestRule.waitForIdle()
        assertEquals(2, loads)
    }

    @Test
    fun with_the_switch_off_a_full_page_does_not_load_more() {
        repository.devices.value = setOf(PlayDevice.SteamDeck)
        repository.known = (1..30).associate {
            "g$it" to DeviceRatings(DeviceRating.Unsupported, DeviceRating.Unsupported, DeviceRating.NotTested, DeviceRating.NotTested)
        }
        var loads = 0
        showDeals({ page(30) }) { loads++ }

        composeTestRule.waitForIdle()
        composeTestRule.mainClock.advanceTimeBy(2_000)
        composeTestRule.waitForIdle()
        assertEquals(0, loads)
    }

    private fun page(rows: Int) = DealsScreenData(
        status = DealsScreenData.Status.DATA,
        deals = (1..rows).map { PreviewDeal.copy(dealID = "d$it", title = "Game $it", gameID = "g$it") }.toPersistentList(),
        loadedCount = rows,
    )

    private fun showDeals(data: () -> DealsScreenData, onLoadMore: () -> Unit) {
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalDeviceRatings provides repository) {
                    ProvideDeviceFeature {
                        DealsContent(
                            data = data(),
                            waitlistIds = persistentSetOf(),
                            onSelectSortField = {},
                            onLoadMore = onLoadMore,
                            onRetry = {},
                            onPeekGame = { _, _, _ -> },
                            onDismissPeek = {},
                            onShare = {},
                            goToWeb = { _, _ -> },
                        )
                    }
                }
            }
        }
    }
}
