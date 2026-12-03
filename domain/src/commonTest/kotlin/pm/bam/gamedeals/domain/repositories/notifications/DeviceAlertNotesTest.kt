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
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.models.ValveDevice.SteamDeck
import pm.bam.gamedeals.domain.models.ValveDevice.SteamOsLinux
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
        var mine: Set<ValveDevice> = setOf(SteamDeck),
        var known: Map<String, DeviceRatings> = emptyMap(),
        var fail: Boolean = false,
    ) : DeviceRatingsRepository {
        override fun observeEnabled(): Flow<Boolean> = flowOf(enabled)
        override fun isEnabled() = enabled
        override fun observeMyDevices(): Flow<Set<ValveDevice>> = flowOf(mine)
        override suspend fun getMyDevices() = mine
        override fun observeDevicesAnswered(): Flow<Boolean> = flowOf(true)
        override suspend fun setMyDevices(devices: Set<ValveDevice>) = Unit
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
        val devices = Devices(mine = setOf(SteamDeck, SteamOsLinux), known = mapOf(gta to mixed))
        assertNull(annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote)

        devices.known = mapOf(gta to unsupported)
        assertEquals(listOf(SteamDeck, SteamOsLinux), annotateDeviceNotes(listOf(waitlist(gta)), devices).single().deviceNote?.devices)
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
        assertEquals("not for SteamOS / Linux", deviceNoteText(listOf(SteamOsLinux)))
        assertEquals("not for your devices", deviceNoteText(listOf(SteamDeck, SteamOsLinux)))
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
