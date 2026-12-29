package pm.bam.gamedeals.domain.repositories.notifications

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.PlayDevice.LinuxPc
import pm.bam.gamedeals.domain.models.PlayDevice.Mac
import pm.bam.gamedeals.domain.models.PlayDevice.SteamDeck
import pm.bam.gamedeals.domain.models.PlayDevice.SteamOs
import pm.bam.gamedeals.domain.models.PlayDevice.WindowsPc
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

// Steam Deck and Linux: alerts are never filtered; a line only says a game won't run when the phone already knows.
class DeviceAlertNotesTest {

    private val gta = "gta"
    private val hades = "hades"
    private val unsupported = DeviceRatings(Unsupported, Unsupported, Unsupported, Verified)
    private val works = DeviceRatings(Verified, Playable, Verified, Verified)

    private class Devices(
        var enabled: Boolean = true,
        var mine: Set<PlayDevice> = setOf(SteamDeck),
        var known: Map<String, DeviceRatings> = emptyMap(),
        var fail: Boolean = false,
        var computers: Boolean = true,
    ) : DeviceRatingsRepository {
        override fun observeEnabled(): Flow<Boolean> = flowOf(enabled)
        override fun isEnabled() = enabled
        override fun observeComputersOffered(): Flow<Boolean> = flowOf(computers)
        override fun areComputersOffered() = computers
        override fun observeMacDealsOnly(): Flow<Boolean> = flowOf(false)
        override fun observeMyDevices(): Flow<Set<PlayDevice>> = flowOf(mine)
        override suspend fun getMyDevices() = mine
        override fun observeDevicesAnswered(): Flow<Boolean> = flowOf(true)
        override suspend fun setMyDevices(devices: Set<PlayDevice>) = Unit
        override fun observeOnlyWorking(): Flow<Boolean> = flowOf(false)
        override suspend fun setOnlyWorking(on: Boolean) = Unit
        override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> {
            if (fail) error("disk")
            return known.filterKeys { it in gameIds }
        }
        override suspend fun getChecks(gameId: String): DeviceChecks? = null
    }

    private fun waitlist(vararg ids: String) = PendingNotificationAlert("w", "Waitlist", ids.map { NotificationDealGame(it, it) })
    private fun kind(kind: AlertKind, id: String) = PendingNotificationAlert("$kind-$id", "$id is in a bundle", emptyList(), gameId = id, kind = kind)

    @Test
    fun known_unsupported_games_get_a_note_on_waitlist_bundle_and_giveaway_alerts_but_not_followed_series() = runTest {
        val devices = Devices(known = mapOf(gta to unsupported, hades to works))
        val alerts = listOf(waitlist(gta, hades), kind(AlertKind.WAITLIST_BUNDLE, gta), kind(AlertKind.WAITLIST_GIVEAWAY, hades), kind(AlertKind.FOLLOWED_SERIES, gta))

        val noted = annotateDeviceNotes(alerts, devices)

        assertEquals(DeviceNote(setOf(gta), listOf(SteamDeck)), noted[0].deviceNote)
        assertEquals(DeviceNote(setOf(gta), listOf(SteamDeck)), noted[1].deviceNote)
        assertNull(noted[2].deviceNote, "it runs on the Deck")
        assertNull(noted[3].deviceNote, "followed-series alerts get no note")
        assertEquals(alerts.size, noted.size, "nothing is filtered")
    }

    @Test
    fun a_game_that_works_on_one_of_several_devices_gets_no_note() = runTest {
        val mixed = DeviceRatings(Unsupported, Playable, Unsupported, Unsupported)
        val devices = Devices(mine = setOf(SteamDeck, SteamOs), known = mapOf(gta to mixed))
        assertNull(annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote)

        devices.known = mapOf(gta to unsupported)
        assertEquals(listOf(SteamDeck, SteamOs), annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote?.devices)
    }

    @Test
    fun windows_and_mac_are_never_named_and_do_not_silence_the_note() = runTest {
        val devices = Devices(mine = setOf(WindowsPc, Mac, SteamDeck), known = mapOf(gta to unsupported))
        assertEquals(listOf(SteamDeck), annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote?.devices)

        devices.known = mapOf(gta to unsupported.copy(mac = true))
        assertNull(annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote, "it has a Mac version")

        for (computers in listOf(setOf(WindowsPc), setOf(Mac), setOf(WindowsPc, Mac))) {
            assertNull(annotateDeviceNotes(listOf(waitlist(gta)), Devices(mine = computers, known = mapOf(gta to unsupported))).single().deviceNote)
        }
    }

    @Test
    fun a_linux_version_means_no_note_for_a_linux_pc() = runTest {
        val devices = Devices(mine = setOf(LinuxPc, SteamOs), known = mapOf(gta to unsupported))
        assertEquals(listOf(LinuxPc, SteamOs), annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote?.devices)

        devices.known = mapOf(gta to unsupported.copy(nativeLinux = true))
        assertNull(annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote)
    }

    @Test
    fun while_the_computers_are_not_offered_the_note_says_steamos_and_linux_as_the_picker_does() = runTest {
        val devices = Devices(mine = setOf(SteamOs), known = mapOf(gta to unsupported), computers = false)
        val note = annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote
        assertEquals("not for SteamOS / Linux", deviceNoteText(note!!.devices))
    }

    @Test
    fun alerts_are_untouched_when_the_feature_is_off_no_devices_are_picked_nothing_is_known_or_the_disk_fails() = runTest {
        val alerts = listOf(waitlist(gta))
        for (devices in listOf(
            Devices(enabled = false, known = mapOf(gta to unsupported)),
            Devices(mine = emptySet(), known = mapOf(gta to unsupported)),
            Devices(),
            Devices(known = mapOf(gta to unsupported), fail = true),
        )) {
            assertSame(alerts, annotateDeviceNotes(alerts, devices))
        }
        assertSame(alerts, annotateDeviceNotes(alerts, null))
    }

    @Test
    fun the_iphone_names_one_device_or_says_your_devices() {
        assertEquals("not for Deck", deviceNoteText(listOf(SteamDeck)))
        assertEquals("not for SteamOS", deviceNoteText(listOf(SteamOs)))
        assertEquals("not for Linux PC", deviceNoteText(listOf(LinuxPc)))
        assertEquals("not for SteamOS / Linux", deviceNoteText(listOf(LinuxPc, SteamOs)))
        assertEquals("not for your devices", deviceNoteText(listOf(SteamDeck, SteamOs)))
    }

    @Test
    fun iphone_lines_carry_the_note() {
        val note = DeviceNote(setOf(gta), listOf(SteamDeck))
        val summaries = iosAlertSummaries(
            listOf(
                waitlist(gta, hades).copy(deviceNote = note),
                kind(AlertKind.WAITLIST_BUNDLE, gta).copy(deviceNote = note),
            ),
        )
        assertEquals("gta · deal expired · not for Deck\nhades · deal expired", summaries[0].body)
        assertEquals("gta is in a bundle · not for Deck", summaries[1].body)
    }
}
