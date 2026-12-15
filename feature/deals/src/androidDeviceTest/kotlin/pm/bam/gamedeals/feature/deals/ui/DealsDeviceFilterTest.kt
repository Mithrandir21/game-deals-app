package pm.bam.gamedeals.feature.deals.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.ProvideDeviceFeature
import pm.bam.gamedeals.common.ui.devices.rememberDeviceFilter
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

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
}

/** The feature switched on, with devices and the filter switch kept in memory. */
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
    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = emptyMap()
    override suspend fun getChecks(gameId: String): DeviceChecks? = null
}
