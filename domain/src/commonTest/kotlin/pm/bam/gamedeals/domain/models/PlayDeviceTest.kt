package pm.bam.gamedeals.domain.models

import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.PlayDevice.LinuxPc
import pm.bam.gamedeals.domain.models.PlayDevice.Mac
import pm.bam.gamedeals.domain.models.PlayDevice.SteamDeck
import pm.bam.gamedeals.domain.models.PlayDevice.SteamMachine
import pm.bam.gamedeals.domain.models.PlayDevice.SteamOs
import pm.bam.gamedeals.domain.models.PlayDevice.WindowsPc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayDeviceTest {

    private val nowhere = DeviceRatings(Unsupported, Unsupported, Unsupported, NotTested)

    @Test
    fun a_game_is_hidden_only_when_unsupported_on_every_device_picked() {
        val mixed = DeviceRatings(deck = Unsupported, steamOs = Playable, machine = NotTested, frame = Verified)
        assertTrue(mixed.runsOnNoneOf(listOf(SteamDeck)))
        assertFalse(mixed.runsOnNoneOf(listOf(SteamDeck, SteamOs)), "it works on SteamOS")
        assertFalse(mixed.runsOnNoneOf(listOf(SteamDeck, SteamMachine)), "not tested isn't unsupported")
        assertFalse(mixed.runsOnNoneOf(emptyList()))
    }

    // The trap found in the investigation: every game runs on Windows, so counting it would hide nothing, ever.
    @Test
    fun windows_does_not_keep_a_game_the_steam_deck_cannot_run() {
        assertTrue(nowhere.runsOnNoneOf(listOf(WindowsPc, SteamDeck)))
        assertFalse(nowhere.runsOnNoneOf(listOf(WindowsPc)), "with Windows alone nothing is hidden")
    }

    @Test
    fun a_linux_version_beats_valves_unsupported_on_a_linux_pc_but_not_on_steamos() {
        assertTrue(nowhere.runsOnNoneOf(listOf(LinuxPc)))
        assertFalse(nowhere.copy(nativeLinux = true).runsOnNoneOf(listOf(LinuxPc)), "Steam lists a Linux version")
        assertFalse(nowhere.runsOnNoneOf(listOf(LinuxPc), CopyPlatforms.of(linux = true)), "the store lists one")
        assertTrue(nowhere.copy(nativeLinux = true).runsOnNoneOf(listOf(SteamOs)), "SteamOS keeps Valve's rating")
        assertFalse(nowhere.copy(steamOs = Playable).runsOnNoneOf(listOf(LinuxPc)), "it runs through Proton")
        assertFalse(nowhere.copy(steamOs = NotTested).runsOnNoneOf(listOf(LinuxPc)), "not rated isn't a no")
    }

    @Test
    fun a_mac_version_keeps_a_game_and_mac_alone_hides_nothing_here() {
        assertTrue(nowhere.runsOnNoneOf(listOf(Mac, SteamDeck)), "nothing says it runs on either")
        assertFalse(nowhere.copy(mac = true).runsOnNoneOf(listOf(Mac, SteamDeck)))
        assertFalse(nowhere.runsOnNoneOf(listOf(Mac, SteamDeck), CopyPlatforms.of(mac = true)))
        assertFalse(nowhere.runsOnNoneOf(listOf(Mac)), "IsThereAnyDeal sends only Mac deals for Mac alone")
        assertFalse(nowhere.runsOnNoneOf(listOf(WindowsPc, Mac)))
    }

    // Accuracy check, 24 Dec 2026: many shops list only Windows on Steam keys, so Steam's own list fills in for those.
    @Test
    fun steams_list_counts_for_steam_copies_only() {
        val steamHasBoth = nowhere.copy(nativeLinux = true, mac = true)
        val steamKey = CopyPlatforms.of(steam = true)
        val elsewhere = CopyPlatforms.Unknown
        assertTrue(steamKey.hasMacVersion(steamHasBoth) && steamKey.hasLinuxVersion(steamHasBoth))
        assertFalse(elsewhere.hasMacVersion(steamHasBoth) || elsewhere.hasLinuxVersion(steamHasBoth))
        assertFalse(steamKey.hasMacVersion(nowhere) || steamKey.hasLinuxVersion(nowhere))
        assertFalse(steamKey.hasMacVersion(null) || steamKey.hasLinuxVersion(null))
        assertTrue(CopyPlatforms.of(mac = true).hasMacVersion(null) && CopyPlatforms.of(linux = true).hasLinuxVersion(null), "the store's word needs no ratings")
    }

    @Test
    fun copy_platforms_keep_their_facts_apart_and_add_up() {
        for (mac in listOf(true, false)) for (linux in listOf(true, false)) for (steam in listOf(true, false)) {
            val copy = CopyPlatforms.of(mac, linux, steam)
            assertEquals(listOf(mac, linux, steam), listOf(copy.mac, copy.linux, copy.steam))
        }
        assertEquals(CopyPlatforms.of(mac = true, steam = true), CopyPlatforms.of(mac = true) + CopyPlatforms.of(steam = true))
        assertEquals(0, CopyPlatforms.Unknown.bits, "what rows saved before this read as")
    }

    // Saved on phones since 1.8.0 (deck, steamos, machine): renaming one would lose people's answers.
    @Test
    fun the_saved_names_never_change() {
        assertEquals(setOf("windows", "mac", "linux", "deck", "steamos", "machine"), PlayDevice.entries.map { it.key }.toSet())
    }

    // Bam's order, 29 Dec 2026: "Other SteamOS device" comes after the devices it is other than. While the computers aren't
    // offered it is "SteamOS / Linux", which stays where it has been since 1.8.0.
    @Test
    fun the_picker_lists_other_steamos_devices_last() {
        assertEquals(listOf("windows", "mac", "linux", "deck", "machine", "steamos"), PlayDevice.entries.map { it.key })
        assertEquals(listOf(SteamDeck, SteamOs, SteamMachine), PlayDevice.valveOnly)
    }
}
