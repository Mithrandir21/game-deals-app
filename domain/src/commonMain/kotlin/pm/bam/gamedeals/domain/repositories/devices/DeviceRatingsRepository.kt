package pm.bam.gamedeals.domain.repositories.devices

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.source.DeviceChecksSource
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags

/**
 * The Steam Deck and Linux feature's phone-side state: which of Valve's devices the user plays on, the Deals tab's
 * "only games that work on my devices" switch, the ratings this phone has already seen, and a game's Deck checks.
 *
 * The device choice never leaves the phone: ratings ride in the per-game signals every phone already fetches, and
 * filtering happens here.
 */
interface DeviceRatingsRepository {
    /** Whether the feature shows at all: the [FeatureFlag.DeviceRatings] and [FeatureFlag.GameSignals] switches are both on. */
    fun observeEnabled(): Flow<Boolean>
    fun isEnabled(): Boolean

    /** The user's devices; empty until they pick some (or after they said none). Only [ValveDevice.pickable] ones. */
    fun observeMyDevices(): Flow<Set<ValveDevice>>
    suspend fun getMyDevices(): Set<ValveDevice>

    /** Whether the user has answered "which devices" at all (picked some, or said none), so prompts stop asking. */
    fun observeDevicesAnswered(): Flow<Boolean>
    suspend fun setMyDevices(devices: Set<ValveDevice>)

    /** The Deals tab's "Only games that work on my devices" switch. Off until turned on. */
    fun observeOnlyWorking(): Flow<Boolean>
    suspend fun setOnlyWorking(on: Boolean)

    /** Ratings this phone last saw for [gameIds], kept on disk: for alerts, and for lists before their signals arrive. */
    suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings>

    /** Valve's Deck checks for [gameId]; null when the Worker hasn't checked it yet. Throws on a failed call. */
    suspend fun getChecks(gameId: String): DeviceChecks?
}

@Serializable
internal data class DevicePrefs(
    /** Keys of the picked devices; null until the user answers. */
    val devices: List<String>? = null,
    val onlyWorking: Boolean = false,
)

internal class DeviceRatingsRepositoryImpl(
    private val storage: Storage,
    private val cache: DeviceRatingsCache,
    private val source: DeviceChecksSource,
    private val featureFlags: FeatureFlags,
    /** Debug builds only: made-up checks for screen reviews. */
    private val sample: DeviceRatingsSampleMode? = null,
) : DeviceRatingsRepository {

    // Source of truth, seeded from storage on first use (null = not loaded yet).
    private val prefs = MutableStateFlow<DevicePrefs?>(null)
    private val loadLock = Mutex()

    override fun observeEnabled(): Flow<Boolean> =
        combine(featureFlags.observe(FeatureFlag.DeviceRatings), featureFlags.observe(FeatureFlag.GameSignals)) { ratings, signals ->
            ratings && signals
        }.distinctUntilChanged()

    override fun isEnabled(): Boolean =
        featureFlags.isEnabled(FeatureFlag.DeviceRatings) && featureFlags.isEnabled(FeatureFlag.GameSignals)

    override fun observeMyDevices(): Flow<Set<ValveDevice>> = observePrefs().map { it.pickedDevices() }.distinctUntilChanged()

    override suspend fun getMyDevices(): Set<ValveDevice> = loaded().pickedDevices()

    override fun observeDevicesAnswered(): Flow<Boolean> = observePrefs().map { it.devices != null }.distinctUntilChanged()

    override suspend fun setMyDevices(devices: Set<ValveDevice>) = update { current ->
        current.copy(devices = ValveDevice.pickable.filter { it in devices }.map { it.key })
    }

    override fun observeOnlyWorking(): Flow<Boolean> = observePrefs().map { it.onlyWorking }.distinctUntilChanged()

    override suspend fun setOnlyWorking(on: Boolean) = update { it.copy(onlyWorking = on) }

    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = cache.known(gameIds)

    override suspend fun getChecks(gameId: String): DeviceChecks? =
        if (sample?.isOn() == true) sampleDeviceChecks(gameId) else source.fetch(gameId)

    private fun observePrefs(): Flow<DevicePrefs> = prefs.onStart { loaded() }.filterNotNull()

    private suspend fun loaded(): DevicePrefs = loadLock.withLock {
        prefs.value ?: (runCatching { storage.getNullable(PREFS_KEY, DevicePrefs.serializer()) }.getOrNull() ?: DevicePrefs())
            .also { prefs.value = it }
    }

    private suspend fun update(change: (DevicePrefs) -> DevicePrefs) {
        val next = change(loaded())
        storage.save(PREFS_KEY, next, DevicePrefs.serializer())
        prefs.value = next
    }

    private fun DevicePrefs.pickedDevices(): Set<ValveDevice> =
        devices.orEmpty().mapNotNull { ValveDevice.fromKey(it) }.filter { it.pickable }.toSet()

    private companion object {
        const val PREFS_KEY = "device_prefs"
    }
}

/**
 * The device ratings this phone has seen in signals, kept on disk (compactly, a few dozen bytes per game) so alerts and
 * lists can use them before, or without, a fresh signals call. Holds the most recently changed [CAP] games.
 */
internal class DeviceRatingsCache(private val storage: Storage) {

    private val lock = Mutex()
    private var entries: LinkedHashMap<String, String>? = null

    /** Remembers [ratings] (game id → ratings); writes to disk only when something changed. */
    suspend fun remember(ratings: Map<String, DeviceRatings>) {
        if (ratings.isEmpty()) return
        lock.withLock {
            val map = load()
            var changed = false
            for ((id, rating) in ratings) {
                val encoded = rating.encode()
                if (map[id] == encoded) continue
                map.remove(id)
                map[id] = encoded
                changed = true
            }
            while (map.size > CAP) {
                map.remove(map.keys.first())
                changed = true
            }
            if (changed) runCatching { storage.save(KEY, map.toMap(), serializer) }
        }
    }

    suspend fun known(gameIds: Collection<String>): Map<String, DeviceRatings> = lock.withLock {
        val map = load()
        gameIds.mapNotNull { id -> map[id]?.let(DeviceRatings::decode)?.let { id to it } }.toMap()
    }

    private suspend fun load(): LinkedHashMap<String, String> = entries ?: LinkedHashMap(
        runCatching { storage.getNullable(KEY, serializer) }.getOrNull().orEmpty(),
    ).also { entries = it }

    internal companion object {
        const val KEY = "device_ratings_seen"
        const val CAP = 1_500
        private val serializer = MapSerializer(String.serializer(), String.serializer())
    }
}
