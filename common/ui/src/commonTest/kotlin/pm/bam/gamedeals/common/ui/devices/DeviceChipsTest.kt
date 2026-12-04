package pm.bam.gamedeals.common.ui.devices

import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.ValveDevice.SteamDeck
import pm.bam.gamedeals.domain.models.ValveDevice.SteamMachine
import pm.bam.gamedeals.domain.models.ValveDevice.SteamOsLinux
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceChipsTest {

    private val ratings = DeviceRatings(deck = Playable, steamOs = Playable, machine = Unsupported, frame = NotTested)

    @Test
    fun one_chip_per_picked_device_the_game_works_on_with_steamos_compatible_as_its_top() {
        val feature = DeviceFeature(enabled = true, myDevices = setOf(SteamDeck, SteamOsLinux, SteamMachine), answered = true)
        assertEquals(listOf(DeviceChip(SteamDeck, top = false), DeviceChip(SteamOsLinux, top = true)), deviceChipsFor(ratings, feature))
        assertEquals(listOf(DeviceChip(SteamDeck, top = true)), deviceChipsFor(ratings.copy(deck = Verified), feature.copy(myDevices = setOf(SteamDeck))))
    }

    @Test
    fun no_chips_while_the_feature_is_off_without_ratings_or_devices() {
        val feature = DeviceFeature(enabled = true, myDevices = setOf(SteamDeck), answered = true)
        assertTrue(deviceChipsFor(ratings, feature.copy(enabled = false)).isEmpty())
        assertTrue(deviceChipsFor(null, feature).isEmpty())
        assertTrue(deviceChipsFor(ratings, feature.copy(myDevices = emptySet())).isEmpty())
    }
}
