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
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository
import pm.bam.gamedeals.feature.deals.ui.DealsViewModel.DealsScreenData

// Steam Deck and Linux: the Deals tab's "Works on my devices" switch when no devices are picked yet.
class DealsDeviceFilterTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val repository = FakeDeviceRatings()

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

        assertEquals(setOf(ValveDevice.SteamDeck), repository.devices.value)
        assertTrue(repository.onlyWorking.value)
    }

    // Device test pass, 17 Dec 2026: with the switch on, a page whose games are all Unsupported adds no rows, so the
    // next page has to load by itself, and again for each such page, or the list sits empty. Thirty rows are well
    // past the load-more point, so with the switch off nothing loads.
    @Test
    fun pages_whose_games_are_all_hidden_load_the_next_page_by_themselves() {
        repository.devices.value = setOf(ValveDevice.SteamDeck)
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
        repository.devices.value = setOf(ValveDevice.SteamDeck)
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

/** The feature switched on, with devices, the filter switch and the on-disk ratings kept in memory. */
private class FakeDeviceRatings : DeviceRatingsRepository {
    val devices = MutableStateFlow<Set<ValveDevice>>(emptySet())
    val onlyWorking = MutableStateFlow(false)
    private val answered = MutableStateFlow(false)

    override fun observeEnabled(): Flow<Boolean> = flowOf(true)
    override fun isEnabled(): Boolean = true
    override fun observeMyDevices(): Flow<Set<ValveDevice>> = devices
    override suspend fun getMyDevices(): Set<ValveDevice> = devices.value
    override fun observeDevicesAnswered(): Flow<Boolean> = answered.map { it }
    override suspend fun setMyDevices(devices: Set<ValveDevice>) {
        this.devices.value = devices
        answered.value = true
    }
    override fun observeOnlyWorking(): Flow<Boolean> = onlyWorking
    override suspend fun setOnlyWorking(on: Boolean) {
        onlyWorking.value = on
    }
    var known: Map<String, DeviceRatings> = emptyMap()
    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = known.filterKeys { it in gameIds }
    override suspend fun getChecks(gameId: String): DeviceChecks? = null
}
