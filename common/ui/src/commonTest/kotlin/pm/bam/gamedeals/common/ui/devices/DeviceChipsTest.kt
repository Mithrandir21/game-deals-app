package pm.bam.gamedeals.common.ui.devices

import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.PlayDevice.LinuxPc
import pm.bam.gamedeals.domain.models.PlayDevice.Mac
import pm.bam.gamedeals.domain.models.PlayDevice.SteamDeck
import pm.bam.gamedeals.domain.models.PlayDevice.SteamMachine
import pm.bam.gamedeals.domain.models.PlayDevice.SteamOs
import pm.bam.gamedeals.domain.models.PlayDevice.WindowsPc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DeviceChipsTest {

    private val ratings = DeviceRatings(deck = Playable, steamOs = Playable, machine = Unsupported, frame = NotTested)
    private val steamKey = CopyPlatforms.of(steam = true)

    private fun feature(vararg devices: PlayDevice) = DeviceFeature(enabled = true, myDevices = devices.toSet(), answered = true, computers = true)

    @Test
    fun one_chip_per_picked_device_the_game_works_on_with_steamos_compatible_as_its_top() {
        assertEquals(
            listOf(DeviceChip(SteamDeck, DeviceMark.Playable), DeviceChip(SteamOs, DeviceMark.Top)),
            deviceChipsFor(ratings, feature(SteamDeck, SteamOs, SteamMachine)),
        )
        assertEquals(listOf(DeviceChip(SteamDeck, DeviceMark.Top)), deviceChipsFor(ratings.copy(deck = Verified), feature(SteamDeck)))
    }

    @Test
    fun no_chips_while_the_feature_is_off_or_without_ratings_or_devices() {
        assertTrue(deviceChipsFor(ratings, feature(SteamDeck).copy(enabled = false)).isEmpty())
        assertTrue(deviceChipsFor(null, feature(SteamDeck)).isEmpty())
        assertTrue(deviceChipsFor(ratings, feature()).isEmpty())
        assertTrue(deviceChipsFor(ratings, feature(Mac).copy(enabled = false), CopyPlatforms.of(mac = true)).isEmpty())
    }

    @Test
    fun windows_never_gets_a_chip() {
        assertTrue(deviceChipsFor(ratings.copy(nativeLinux = true, mac = true), feature(WindowsPc), steamKey).isEmpty())
    }

    @Test
    fun mac_goes_by_the_copy_shown_even_before_any_ratings_arrive() {
        val mac = listOf(DeviceChip(Mac, DeviceMark.Version))
        assertEquals(mac, deviceChipsFor(null, feature(Mac), CopyPlatforms.of(mac = true)))
        assertEquals(mac, deviceChipsFor(ratings.copy(mac = true), feature(Mac), steamKey))
        assertTrue(deviceChipsFor(ratings.copy(mac = true), feature(Mac), CopyPlatforms.Unknown).isEmpty(), "Steam has a Mac version, this copy may not")
    }

    @Test
    fun a_linux_pc_tells_a_linux_version_from_proton() {
        assertEquals(listOf(DeviceChip(LinuxPc, DeviceMark.Version)), deviceChipsFor(ratings.copy(nativeLinux = true), feature(LinuxPc), steamKey))
        assertEquals(listOf(DeviceChip(LinuxPc, DeviceMark.Proton)), deviceChipsFor(ratings, feature(LinuxPc), steamKey))
        assertEquals(
            listOf(DeviceChip(LinuxPc, DeviceMark.Version)),
            deviceChipsFor(ratings.copy(steamOs = Unsupported, nativeLinux = true), feature(LinuxPc), steamKey),
            "native, whatever Valve says",
        )
        assertTrue(deviceChipsFor(ratings.copy(steamOs = Unsupported), feature(LinuxPc), steamKey).isEmpty())
    }

    // Everyone who picked "SteamOS / Linux" before now has both: their rows mustn't say the same rating twice.
    @Test
    fun with_steamos_picked_too_the_shared_rating_shows_once() {
        assertEquals(listOf(DeviceChip(SteamOs, DeviceMark.Top)), deviceChipsFor(ratings, feature(SteamOs, LinuxPc), steamKey))
        assertEquals(
            listOf(DeviceChip(LinuxPc, DeviceMark.Version), DeviceChip(SteamOs, DeviceMark.Top)),
            deviceChipsFor(ratings.copy(nativeLinux = true), feature(SteamOs, LinuxPc), steamKey),
        )
    }

    @Test
    fun chips_come_in_the_order_the_picker_lists_the_devices() {
        val everywhere = DeviceRatings(deck = Verified, steamOs = Playable, machine = Verified, frame = NotTested, nativeLinux = true, mac = true)
        val all = feature(*PlayDevice.entries.toTypedArray())
        assertEquals(listOf(Mac, LinuxPc, SteamDeck, SteamMachine, SteamOs), deviceChipsFor(everywhere, all, steamKey).map { it.device })
        val valve = feature(SteamDeck, SteamOs, SteamMachine).copy(computers = false)
        assertEquals(listOf(SteamDeck, SteamOs, SteamMachine), deviceChipsFor(everywhere, valve, steamKey).map { it.device })
    }

    @Test
    fun the_picker_offers_the_computers_only_while_they_are_switched_on() {
        assertEquals(PlayDevice.entries.toList(), feature().choices)
        assertEquals(listOf(SteamDeck, SteamOs, SteamMachine), feature().copy(computers = false).choices)
    }
}
