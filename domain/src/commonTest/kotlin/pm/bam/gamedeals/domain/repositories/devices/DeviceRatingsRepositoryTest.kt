package pm.bam.gamedeals.domain.repositories.devices

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.models.GameSignalsBatch
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.PlayDevice.LinuxPc
import pm.bam.gamedeals.domain.models.PlayDevice.Mac
import pm.bam.gamedeals.domain.models.PlayDevice.SteamDeck
import pm.bam.gamedeals.domain.models.PlayDevice.SteamMachine
import pm.bam.gamedeals.domain.models.PlayDevice.SteamOs
import pm.bam.gamedeals.domain.models.PlayDevice.WindowsPc
import pm.bam.gamedeals.domain.repositories.signals.GameSignalsRepositoryImpl
import pm.bam.gamedeals.domain.source.DeviceChecksSource
import pm.bam.gamedeals.domain.source.GameSignalsSource
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.testing.FakeFeatureFlags
import pm.bam.gamedeals.testing.TestingLoggingListener
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceRatingsRepositoryTest {

    private val hades = "018d937f-07c2-7155-b6e2-f5f9b3c5b7a5"
    private val gta = "018d937f-1ae9-734c-ba47-bd357cf07edd"
    private val storage = JsonStorage()
    private val flags = FakeFeatureFlags(mapOf(FeatureFlag.PlatformLabels to true))
    private val checks = mutableMapOf<String, DeviceChecks>()
    private val source = object : DeviceChecksSource {
        override suspend fun fetch(gameId: String): DeviceChecks? = checks[gameId]
    }

    private fun repository(store: Storage = storage) = DeviceRatingsRepositoryImpl(store, DeviceRatingsCache(store), source, flags)

    private val hadesRatings = DeviceRatings(Verified, Playable, Verified, Verified)
    private val gtaRatings = DeviceRatings(Unsupported, Unsupported, Unsupported, Verified, nativeLinux = false)

    @Test
    fun ratings_survive_the_compact_disk_form_and_junk_is_refused() {
        val all = DeviceRating.entries
        val flags = listOf(true, false)
        for (deck in all) for (os in all) for (linux in flags) for (base in flags) for (mac in flags) {
            val ratings = DeviceRatings(deck, os, all[(deck.ordinal + 1) % 4], all[(os.ordinal + 2) % 4], linux, base, mac)
            assertEquals(ratings, DeviceRatings.decode(ratings.encode()))
        }
        listOf("", "3333", "3333L", "3393--", "3333X-", "3333-Bx", "3333LBMM").forEach { assertNull(DeviceRatings.decode(it), it) }
    }

    @Test
    fun ratings_saved_before_the_mac_flag_are_still_read() {
        assertEquals(DeviceRatings(Verified, Playable, Unsupported, NotTested, nativeLinux = true, fromBaseGame = true), DeviceRatings.decode("3210LB"))
    }

    @Test
    fun devices_start_unanswered_and_survive_a_restart() = runTest {
        val first = repository()
        assertEquals(emptySet(), first.getMyDevices())
        assertFalse(first.observeDevicesAnswered().first())

        first.setMyDevices(setOf(WindowsPc, Mac, SteamOs))

        assertEquals(setOf(WindowsPc, Mac, SteamOs), first.observeMyDevices().first())
        val restarted = repository()
        assertEquals(setOf(WindowsPc, Mac, SteamOs), restarted.getMyDevices(), "SteamOS picked on its own stays on its own")
        assertTrue(restarted.observeDevicesAnswered().first())
    }

    @Test
    fun saying_none_counts_as_an_answer() = runTest {
        val repository = repository()
        repository.setMyDevices(emptySet())
        assertTrue(repository.observeDevicesAnswered().first())
        assertEquals(emptySet(), repository.getMyDevices())
    }

    // What 1.8.2 saved, word for word.
    @Test
    fun an_old_steamos_linux_answer_ticks_both_until_the_user_changes_it() = runTest {
        storage.raw["device_prefs"] = """{"devices":["deck","steamos"],"onlyWorking":true}"""
        val repository = repository()
        assertEquals(setOf(SteamDeck, SteamOs, LinuxPc), repository.getMyDevices())
        assertTrue(repository.observeDevicesAnswered().first())
        assertTrue(repository.observeOnlyWorking().first(), "the Deals switch is kept")

        repository.setMyDevices(setOf(SteamDeck, SteamOs))
        assertEquals(setOf(SteamDeck, SteamOs), repository().getMyDevices(), "unticking Linux PC sticks")
    }

    @Test
    fun an_old_none_of_these_is_asked_again_once_the_computers_are_offered() = runTest {
        storage.raw["device_prefs"] = """{"devices":[],"onlyWorking":false}"""
        flags.set(FeatureFlag.PlatformLabels, false)
        assertTrue(repository().observeDevicesAnswered().first(), "nothing new to ask about yet")

        flags.set(FeatureFlag.PlatformLabels, true)
        val repository = repository()
        assertFalse(repository.observeDevicesAnswered().first())

        repository.setMyDevices(emptySet())
        assertTrue(repository.observeDevicesAnswered().first(), "asked only once more")
        assertTrue(repository().observeDevicesAnswered().first())
    }

    @Test
    fun an_old_unanswered_question_stays_unanswered() = runTest {
        storage.raw["device_prefs"] = """{"devices":null,"onlyWorking":true}"""
        assertFalse(repository().observeDevicesAnswered().first())
    }

    @Test
    fun with_the_labels_switched_off_only_valves_devices_show_and_the_computers_stay_saved() = runTest {
        val repository = repository()
        repository.setMyDevices(setOf(WindowsPc, Mac, LinuxPc, SteamDeck))
        flags.set(FeatureFlag.PlatformLabels, false)

        assertFalse(repository.areComputersOffered())
        assertEquals(setOf(SteamDeck, SteamOs), repository.observeMyDevices().first(), "Linux PC goes back to SteamOS / Linux")
        repository.setMyDevices(setOf(SteamMachine))
        assertEquals(setOf(SteamMachine), repository.getMyDevices())

        flags.set(FeatureFlag.PlatformLabels, true)
        assertEquals(setOf(WindowsPc, Mac, SteamMachine), repository.getMyDevices(), "Linux went with SteamOS / Linux")
    }

    @Test
    fun an_answer_given_while_the_labels_are_off_reads_like_an_old_one() = runTest {
        flags.set(FeatureFlag.PlatformLabels, false)
        repository().setMyDevices(setOf(SteamOs))
        flags.set(FeatureFlag.PlatformLabels, true)
        assertEquals(setOf(SteamOs, LinuxPc), repository().getMyDevices())
    }

    @Test
    fun only_mac_deals_are_asked_for_when_mac_is_the_only_device_that_counts() = runTest {
        flags.set(FeatureFlag.DeviceRatings, true)
        val repository = repository()
        suspend fun asks(vararg devices: PlayDevice): Boolean {
            repository.setMyDevices(devices.toSet())
            return repository.observeMacDealsOnly().first()
        }
        assertFalse(asks(Mac), "the Deals switch is off")
        repository.setOnlyWorking(true)
        assertTrue(asks(Mac))
        assertTrue(asks(WindowsPc, Mac), "Windows doesn't count")
        assertFalse(asks(Mac, SteamDeck))
        assertFalse(asks(WindowsPc))
        assertFalse(asks())
        repository.setMyDevices(setOf(Mac))
        flags.set(FeatureFlag.PlatformLabels, false)
        assertFalse(repository.observeMacDealsOnly().first(), "Mac isn't on offer")
        flags.set(FeatureFlag.PlatformLabels, true)
        flags.set(FeatureFlag.DeviceRatings, false)
        assertFalse(repository.observeMacDealsOnly().first(), "the feature is off")
    }

    @Test
    fun the_deals_switch_is_off_until_turned_on_and_is_remembered() = runTest {
        assertFalse(repository().observeOnlyWorking().first())
        repository().setOnlyWorking(true)
        assertTrue(repository().observeOnlyWorking().first())
    }

    @Test
    fun an_unreadable_saved_choice_counts_as_unanswered() = runTest {
        storage.raw["device_prefs"] = "{not json"
        assertEquals(emptySet(), repository().getMyDevices())
        assertFalse(repository().observeDevicesAnswered().first())
    }

    @Test
    fun the_feature_shows_only_with_both_switches_on_and_is_off_by_default() = runTest {
        val repository = repository()
        assertFalse(repository.isEnabled())
        assertFalse(repository.observeEnabled().first())

        flags.set(FeatureFlag.DeviceRatings, true)
        assertTrue(repository.observeEnabled().first())

        flags.set(FeatureFlag.GameSignals, false)
        assertFalse(repository.isEnabled())
        assertFalse(repository.observeEnabled().first())
    }

    @Test
    fun seen_ratings_are_kept_on_disk_and_written_only_when_they_change() = runTest {
        val cache = DeviceRatingsCache(storage)
        cache.remember(mapOf(hades to hadesRatings, gta to gtaRatings))
        val writes = storage.writes
        cache.remember(mapOf(hades to hadesRatings))
        assertEquals(writes, storage.writes, "nothing changed, nothing written")

        assertEquals(mapOf(hades to hadesRatings, gta to gtaRatings), repository().knownRatings(listOf(hades, gta, "other")))
    }

    @Test
    fun the_cache_drops_the_oldest_games_past_its_cap() = runTest {
        val cache = DeviceRatingsCache(storage)
        val ids = (0..DeviceRatingsCache.CAP).map { "game-$it" }
        cache.remember(ids.associateWith { hadesRatings })

        val known = DeviceRatingsCache(storage).known(ids)
        assertEquals(DeviceRatingsCache.CAP, known.size)
        assertFalse("game-0" in known)
    }

    @Test
    fun checks_come_from_the_worker_and_none_is_null() = runTest {
        checks[hades] = DeviceChecks(emptyList())
        assertEquals(DeviceChecks(emptyList()), repository().getChecks(hades))
        assertNull(repository().getChecks(gta))
    }

    @Test
    fun signals_put_their_device_ratings_on_disk_only_while_the_switch_is_on() = runTest {
        val cache = DeviceRatingsCache(storage)
        val signalsSource = object : GameSignalsSource {
            override suspend fun fetch(gameIds: List<String>) = GameSignalsBatch(
                games = listOf(GameSignals(hades, 0, emptyList(), devices = hadesRatings), GameSignals(gta, 0, emptyList())),
                pending = emptyList(),
            )
        }
        val signals = GameSignalsRepositoryImpl(signalsSource, Clock { 0 }, TestingLoggingListener(), flags, cache)

        signals.getSignals(listOf(hades, gta))
        assertEquals(emptyMap(), cache.known(listOf(hades)))

        flags.set(FeatureFlag.DeviceRatings, true)
        GameSignalsRepositoryImpl(signalsSource, Clock { 0 }, TestingLoggingListener(), flags, cache).getSignals(listOf(hades, gta))
        assertEquals(mapOf(hades to hadesRatings), cache.known(listOf(hades, gta)))
    }
}

/** Storage that really serializes, like the phone's: what isn't valid JSON for the type can't be read back. */
private class JsonStorage : Storage {
    val raw = mutableMapOf<String, String>()
    var writes = 0
    private val json = Json

    override suspend fun <T : Any> getNullable(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T? =
        raw[storageKey]?.let { json.decodeFromString(deserializationStrategy, it) } ?: defaultValue

    override suspend fun <T : Any> get(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T =
        getNullable(storageKey, deserializationStrategy, defaultValue) ?: error("no value for $storageKey")

    override suspend fun <T : Any> save(storageKey: String, data: T, serializationStrategy: SerializationStrategy<T>, overwrite: Boolean): Boolean {
        raw[storageKey] = json.encodeToString(serializationStrategy, data)
        writes++
        return true
    }

    override suspend fun containsKey(storageKey: String): Boolean = storageKey in raw
    override suspend fun remove(storageKey: String): Boolean = raw.remove(storageKey) != null
}
