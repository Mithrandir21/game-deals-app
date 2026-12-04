package pm.bam.gamedeals.domain.repositories.signals

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsCache
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsSampleMode
import pm.bam.gamedeals.domain.repositories.devices.sampleDeviceRatings
import pm.bam.gamedeals.domain.source.GameSignalsSource
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.logging.warn

/**
 * Public per-game signals (sale history, reviews, players, ITAD counts) for list rows, from the Game Deals Worker.
 * The Worker refreshes each game from ITAD once a day, so this costs the shared ITAD allowance nothing per phone.
 * With the [FeatureFlag.GameSignals] switch off there are none.
 */
interface GameSignalsRepository {
    /**
     * Signals for whichever of [gameIds] the Worker has: from memory when fetched in the last [FRESH_FOR_MS], the
     * rest in batched calls. Best-effort: games the Worker is still fetching, or a failed call, are simply absent
     * (an older copy is used when there is one). Ids that aren't ITAD game ids are ignored.
     */
    suspend fun getSignals(gameIds: Collection<String>): Map<String, GameSignals>

    /** Whether signals are shown at all (the remote switch), so screens can drop the ones they hold when it turns off. */
    fun observeEnabled(): Flow<Boolean> = flowOf(true)

    companion object {
        const val FRESH_FOR_MS: Long = 6 * 60 * 60 * 1000
    }
}

internal class GameSignalsRepositoryImpl(
    private val source: GameSignalsSource,
    private val clock: Clock,
    private val logger: Logger,
    private val featureFlags: FeatureFlags,
    /** Keeps the device ratings that arrive with signals on disk, while the device ratings switch is on. */
    private val deviceRatingsCache: DeviceRatingsCache? = null,
    /** Debug builds only: made-up device ratings for screen reviews. */
    private val deviceSample: DeviceRatingsSampleMode? = null,
) : GameSignalsRepository {

    private class Cached(val signals: GameSignals, val fetchedAt: Long)

    private val mutex = Mutex()
    private val cache = mutableMapOf<String, Cached>()

    // Games the Worker said it is still fetching: not asked about again until this time.
    private val pendingUntil = mutableMapOf<String, Long>()

    // Games being fetched right now, so a second screen asking for one waits for that call instead of making its own.
    private val inFlight = mutableMapOf<String, CompletableDeferred<Unit>>()

    override fun observeEnabled(): Flow<Boolean> = featureFlags.observe(FeatureFlag.GameSignals)

    override suspend fun getSignals(gameIds: Collection<String>): Map<String, GameSignals> {
        // Switched off: no Worker calls, and what is already in memory isn't shown either.
        if (!featureFlags.isEnabled(FeatureFlag.GameSignals)) return emptyMap()
        val ids = gameIds.filter { ITAD_ID.matches(it) }.distinct()
        if (ids.isEmpty()) return emptyMap()
        val now = clock.nowMillis()
        val result = mutableMapOf<String, GameSignals>()
        val awaited = mutableListOf<Pair<String, CompletableDeferred<Unit>>>()
        val mine = mutableMapOf<String, CompletableDeferred<Unit>>()
        val toFetch = mutex.withLock {
            ids.filter { id ->
                val cached = cache[id]
                cached?.let { result[id] = it.signals }
                val fresh = cached != null && now - cached.fetchedAt < GameSignalsRepository.FRESH_FOR_MS
                when {
                    fresh || (pendingUntil[id] ?: 0L) > now -> false
                    id in inFlight -> {
                        awaited += id to inFlight.getValue(id)
                        false
                    }
                    else -> {
                        inFlight[id] = CompletableDeferred<Unit>().also { mine[id] = it }
                        true
                    }
                }
            }
        }
        try {
            fetchInChunks(toFetch, now, result, mine)
        } finally {
            // Release the waiting screens whatever happened, cancellation included: every game this call reserved,
            // also those in batches a cancellation skipped, or later calls for them would wait forever.
            withContext(NonCancellable) { mutex.withLock { release(mine, mine.keys) } }
        }
        for ((id, done) in awaited) {
            done.await()
            mutex.withLock { cache[id]?.let { result[id] = it.signals } }
        }
        if (deviceSample?.isOn() == true) {
            return result.mapValues { (id, signals) -> if (signals.devices == null) signals.copy(devices = sampleDeviceRatings(id)) else signals }
        }
        return result
    }

    private suspend fun fetchInChunks(
        toFetch: List<String>,
        now: Long,
        result: MutableMap<String, GameSignals>,
        mine: MutableMap<String, CompletableDeferred<Unit>>,
    ) {
        for (chunk in toFetch.chunked(GameSignalsSource.MAX_IDS)) {
            try {
                val batch = try {
                    source.fetch(chunk)
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Throwable) {
                    warn(logger, error) { "Game signals couldn't be loaded for ${chunk.size} games" }
                    continue
                }
                mutex.withLock {
                    batch.games.forEach { signals ->
                        cache[signals.gameId] = Cached(signals, now)
                        pendingUntil.remove(signals.gameId)
                        if (signals.gameId in chunk) result[signals.gameId] = signals
                    }
                    batch.pending.forEach { pendingUntil[it] = now + PENDING_RETRY_MS }
                    trim()
                }
                if (deviceRatingsCache != null && featureFlags.isEnabled(FeatureFlag.DeviceRatings)) {
                    deviceRatingsCache.remember(batch.games.mapNotNull { game -> game.devices?.let { game.gameId to it } }.toMap())
                }
            } finally {
                // Screens waiting on this batch can go on as soon as it's done.
                withContext(NonCancellable) { mutex.withLock { release(mine, chunk) } }
            }
        }
    }

    /** Completes this call's reservations for [ids] and drops them, leaving any a later call has made since. */
    private fun release(mine: MutableMap<String, CompletableDeferred<Unit>>, ids: Collection<String>) {
        ids.toList().forEach { id ->
            val done = mine.remove(id) ?: return@forEach
            if (inFlight[id] === done) inFlight.remove(id)
            done.complete(Unit)
        }
    }

    /** Keeps memory bounded: drops expired pending marks, and the oldest entries once there are more than [MAX_CACHED]. */
    private fun trim() {
        // Every time, not only when the cache is full: games the Worker keeps reporting as pending never reach the cache.
        pendingUntil.entries.removeAll { it.value <= clock.nowMillis() }
        if (cache.size <= MAX_CACHED) return
        cache.entries.sortedBy { it.value.fetchedAt }.take(cache.size - MAX_CACHED + MAX_CACHED / 4)
            .forEach { cache.remove(it.key) }
    }

    private companion object {
        /** The Worker fetches pending games in the background; this is roughly how long that takes to be worth asking. */
        const val PENDING_RETRY_MS: Long = 60 * 1000
        const val MAX_CACHED = 2_000
        val ITAD_ID = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    }
}
