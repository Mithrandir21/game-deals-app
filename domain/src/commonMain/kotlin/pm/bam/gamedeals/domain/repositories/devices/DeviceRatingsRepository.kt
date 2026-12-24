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
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.isMacOnly
import pm.bam.gamedeals.domain.source.DeviceChecksSource
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags

/**
 * The Steam Deck and Linux feature's phone-side state: which devices the user plays on, the Deals tab's
 * "only games that work on my devices" switch, the ratings this phone has already seen, and a game's Deck checks.
 *
 * The device choice is saved only on the phone: ratings ride in the per-game signals every phone already fetches, and
 * filtering happens here. The one request that hints at it is [observeMacDealsOnly]'s, which asks IsThereAnyDeal for Mac
 * deals the way any Deals filter does, with nothing about the user.
 */
interface DeviceRatingsRepository {
    /** Whether the feature shows at all: the [FeatureFlag.DeviceRatings] and [FeatureFlag.GameSignals] switches are both on. */
    fun observeEnabled(): Flow<Boolean>
    fun isEnabled(): Boolean

    /** Whether Windows PC, Mac and Linux PC are offered too ([FeatureFlag.PlatformLabels]); otherwise only Valve's devices are. */
    fun observeComputersOffered(): Flow<Boolean>
    fun areComputersOffered(): Boolean

    /**
     * The user's devices; empty until they pick some (or after they said none). While the computers aren't offered, only
     * Valve's devices, with [PlayDevice.SteamOs] standing for Linux PCs too.
     */
    fun observeMyDevices(): Flow<Set<PlayDevice>>
    suspend fun getMyDevices(): Set<PlayDevice>

    /**
     * Whether the user has answered "which devices" at all (picked some, or said none), so prompts stop asking. Someone who
     * said none before the computers were offered hasn't answered yet: their own device may be on the list now.
     */
    fun observeDevicesAnswered(): Flow<Boolean>
    suspend fun setMyDevices(devices: Set<PlayDevice>)

    /** The Deals tab's "Only games that work on my devices" switch. Off until turned on. */
    fun observeOnlyWorking(): Flow<Boolean>
    suspend fun setOnlyWorking(on: Boolean)

    /** The switch is on and only Mac counts among the user's devices, so the Deals tab asks for deals listed for Mac. */
    fun observeMacDealsOnly(): Flow<Boolean>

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
    /** [devices] was answered with the computers offered too. Before that "steamos" meant SteamOS and Linux PCs alike. */
    val computersOffered: Boolean = false,
) {
    /** The picked devices as they show now: with the computers not offered, SteamOS stands for Linux PCs again. */
    fun picked(computers: Boolean): Set<PlayDevice> {
        val saved = devices.orEmpty().mapNotNull { PlayDevice.fromKey(it) }.toSet()
        val all = if (!computersOffered && PlayDevice.SteamOs in saved) saved + PlayDevice.LinuxPc else saved
        if (computers) return all
        val linux = if (PlayDevice.LinuxPc in all) setOf(PlayDevice.SteamOs) else emptySet()
        return all.filterNot { it.isComputer }.toSet() + linux
    }

    fun isAnswered(computers: Boolean): Boolean = devices != null && (devices.isNotEmpty() || computersOffered || !computers)

    /** A new answer. With the computers not offered, the ones picked before stay saved, and Linux PC follows SteamOS. */
    fun withPicked(picked: Set<PlayDevice>, computers: Boolean): DevicePrefs {
        val keep = when {
            computers -> picked
            !computersOffered -> picked.filterNot { it.isComputer }
            else -> picked.filterNot { it.isComputer } + picked(computers = true).filter { it == PlayDevice.WindowsPc || it == PlayDevice.Mac } +
                (if (PlayDevice.SteamOs in picked) listOf(PlayDevice.LinuxPc) else emptyList())
        }
        return copy(devices = PlayDevice.entries.filter { it in keep }.map { it.key }, computersOffered = computersOffered || computers)
    }
}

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

    override fun observeComputersOffered(): Flow<Boolean> = featureFlags.observe(FeatureFlag.PlatformLabels).distinctUntilChanged()

    override fun areComputersOffered(): Boolean = featureFlags.isEnabled(FeatureFlag.PlatformLabels)

    override fun observeMyDevices(): Flow<Set<PlayDevice>> =
        combine(observePrefs(), observeComputersOffered()) { prefs, computers -> prefs.picked(computers) }.distinctUntilChanged()

    override suspend fun getMyDevices(): Set<PlayDevice> = loaded().picked(areComputersOffered())

    override fun observeDevicesAnswered(): Flow<Boolean> =
        combine(observePrefs(), observeComputersOffered()) { prefs, computers -> prefs.isAnswered(computers) }.distinctUntilChanged()

    override suspend fun setMyDevices(devices: Set<PlayDevice>) {
        val computers = areComputersOffered()
        update { it.withPicked(devices, computers) }
    }

    override fun observeOnlyWorking(): Flow<Boolean> = observePrefs().map { it.onlyWorking }.distinctUntilChanged()

    override suspend fun setOnlyWorking(on: Boolean) = update { it.copy(onlyWorking = on) }

    override fun observeMacDealsOnly(): Flow<Boolean> =
        combine(observeEnabled(), observeOnlyWorking(), observeMyDevices()) { enabled, on, devices -> enabled && on && devices.isMacOnly() }
            .distinctUntilChanged()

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
