package pm.bam.gamedeals.domain.repositories.waitlist

import kotlin.coroutines.cancellation.CancellationException
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import pm.bam.gamedeals.common.exceptions.StorageUnavailableException
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.domain.repositories.cache.LIBRARY_REUSE_MILLIS
import pm.bam.gamedeals.domain.repositories.cache.RecentResult
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.db.cache.WaitlistGameIdEntry
import pm.bam.gamedeals.domain.db.dao.WaitlistDao
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.BundleGamePrice
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.RepoUpdateResult
import pm.bam.gamedeals.domain.models.WaitlistDisplayItem
import pm.bam.gamedeals.domain.models.WaitlistDisplaySnapshot
import pm.bam.gamedeals.domain.models.WaitlistEntry
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.domain.source.DealsSource
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.logging.runCatchingLogged

/**
 * The user's ITAD waitlist (epic #219). Replaces the removed local Favourites (Phase 3); the heart is
 * login-gated and writes here. Mirrors the old `FavouritesRepository` shape so call sites swap cleanly.
 *
 * Backed by [ItadAccountSource] (remote) over a Room-persisted **gameId set** ([WaitlistDao]) for reactive
 * UI (ITAD caching strategy, Phase 7a, #268): the id set survives process death, so the heart state is
 * correct **instantly on cold start and offline** instead of empty-until-refresh. [getWaitlist] is the
 * remote-as-truth reconcile (replaces the cached id set); [toggleWaitlist] is **remote-first** (await the
 * ITAD add/remove, then update Room) so Room never holds an unconfirmed edit and the reconcile is always
 * safe. The observed set is auth-gated — empty whenever logged out — and the rows are cleared on logout.
 * All writes are login-gated.
 */
interface WaitlistRepository {
    fun observeWaitlistIds(): Flow<ImmutableSet<String>>
    fun observeIsWaitlisted(gameId: String): Flow<Boolean>
    suspend fun getWaitlist(): List<WaitlistEntry>

    /**
     * The enriched + priced waitlist snapshot for the dashboard list. Emits the persisted cache first
     * (instant/offline render) and then each [refreshWaitlistDisplay] result. Null until a snapshot exists.
     * Callers still combine this with [observeWaitlistIds] to drop just-removed rows without a refetch.
     */
    fun observeWaitlistDisplay(): Flow<WaitlistDisplaySnapshot?>

    /**
     * Reconciles the waitlist from remote (also refreshing the id set) and merges a batched price lookup
     * into the enriched display snapshot, persisting it. Prices are best-effort — a price failure yields
     * entry-only rows rather than blanking the list. Throws if the waitlist fetch itself fails (the caller
     * keeps showing the cached snapshot).
     */
    suspend fun refreshWaitlistDisplay()

    /**
     * [refreshWaitlistDisplay], returning the snapshot it built and kept. Its rows come from the one waitlist read the
     * refresh made, so they are that waitlist's games. Null when signed out, or when the account changed before the
     * snapshot could be kept. Throws as [refreshWaitlistDisplay] does.
     */
    suspend fun rebuildWaitlistDisplay(): WaitlistDisplaySnapshot?

    /** Wipes the locally-cached id set + display snapshot (no remote call) — used to clear the row on logout. */
    suspend fun clearLocal()

    /**
     * Adds/removes [gameId] on the user's ITAD waitlist, returning [RepoUpdateResult]. When logged
     * out this is a no-op and returns [RepoUpdateResult.NOT_LOGGED_IN] so the UI can route the user
     * to sign in (the heart is login-gated — there is no local waitlist). A failed remote write returns
     * [RepoUpdateResult.FAILED] rather than throwing.
     */
    suspend fun toggleWaitlist(gameId: String): RepoUpdateResult
}

/** Chunk size for the batched `/games/prices/v3` lookup, to stay under ITAD's per-request id cap. */
private const val PRICE_BATCH_SIZE = 100

internal class WaitlistRepositoryImpl(
    private val accountSource: ItadAccountSource,
    private val authTokenStore: AuthTokenStore,
    private val waitlistDao: WaitlistDao,
    private val analytics: Analytics,
    private val dealsSource: DealsSource,
    private val regionRepository: RegionRepository,
    private val displayStore: WaitlistDisplayStore,
    private val clock: Clock,
    private val logger: Logger,
) : WaitlistRepository {

    // Hot snapshot of the enriched list, seeded lazily from persistent storage on first collection.
    private val displayFlow = MutableStateFlow<WaitlistDisplaySnapshot?>(null)

    // App start asks for the waitlist from several places within seconds (library sync, Home recommendations); one fetch serves them.
    private val recentWaitlist = RecentResult<List<WaitlistEntry>>(clock, LIBRARY_REUSE_MILLIS)

    // Auth-gated so the persisted id set is never surfaced while logged out (it is also cleared on logout,
    // but this guards the window before a reconcile and any cross-account switch).
    override fun observeWaitlistIds(): Flow<ImmutableSet<String>> =
        combine(authTokenStore.observeAuthState(), waitlistDao.observeAll()) { authState, rows ->
            if (authState is AuthState.LoggedIn) rows.map { it.gameId }.toImmutableSet() else persistentSetOf()
        }

    override fun observeIsWaitlisted(gameId: String): Flow<Boolean> =
        observeWaitlistIds().map { gameId in it }

    override fun observeWaitlistDisplay(): Flow<WaitlistDisplaySnapshot?> =
        displayFlow.onStart {
            if (displayFlow.value != null) return@onStart
            // Only the signed-in session's snapshot: a read that a sign-out overtakes must not bring the old one back.
            // A Keychain that can't be read yet (iOS, before first unlock) leaves the display unread rather than failing every
            // collector: the app-scope widget export collects this at launch, background launches included.
            val session = try {
                authTokenStore.currentSessionId()
            } catch (_: StorageUnavailableException) {
                null
            } ?: return@onStart
            val stored = displayStore.get() ?: return@onStart
            authTokenStore.ifSessionCurrent(session) { displayFlow.compareAndSet(null, stored) }
        }

    override suspend fun getWaitlist(): List<WaitlistEntry> {
        val session = authTokenStore.currentSessionId()
        if (session == null) {
            recentWaitlist.invalidate()
            waitlistDao.clear()
            return emptyList()
        }
        return recentWaitlist.get(key = session) {
            accountSource.getWaitlist().also { entries ->
                // A list that arrives after its account signed out is dropped, not saved for the next one.
                authTokenStore.ifSessionCurrent(session) { waitlistDao.replaceAll(entries.map { it.gameId }) }
            }
        }
    }

    override suspend fun refreshWaitlistDisplay() {
        rebuildWaitlistDisplay()
    }

    override suspend fun rebuildWaitlistDisplay(): WaitlistDisplaySnapshot? {
        val session = authTokenStore.currentSessionId()
        // Reuses the reconcile (clears the dao + returns empty when logged out, else replaces the id set).
        val entries = getWaitlist()
        if (session == null || entries.isEmpty()) {
            // Logged out or an empty waitlist — wipe the display cache so cold start isn't stale.
            val empty = WaitlistDisplaySnapshot(regionCode = currentRegion(), refreshedAtEpochMs = clock.nowMillis())
            displayStore.clear()
            displayFlow.value = empty
            return empty.takeIf { session != null }
        }
        val region = currentRegion()
        val prices = fetchPrices(entries.map { it.gameId })
        // A game whose price request failed keeps the price last shown for it in this region, so a passing outage (or
        // a list served from the short reuse window while offline) doesn't blank every price on the list and empty the
        // widget. A game whose request worked shows exactly what came back: no deal means no price.
        val lastKnown = if (prices.failedIds.isEmpty()) emptyMap() else lastSnapshotIn(region)
        val items = entries.map { entry ->
            lastKnown[entry.gameId]?.takeIf { entry.gameId in prices.failedIds }?.withEntry(entry)
                ?: entry.toDisplayItem(prices.byGameId[entry.gameId])
        }
        val snapshot = WaitlistDisplaySnapshot(items = items, regionCode = region, refreshedAtEpochMs = clock.nowMillis(), priceFetchIncomplete = prices.failedIds.isNotEmpty())
        // Priced after a sign-out (or for an account that has since been replaced): not this user's waitlist any more.
        return authTokenStore.ifSessionCurrent(session) {
            displayStore.replace(snapshot)
            displayFlow.value = snapshot
            snapshot
        }
    }

    override suspend fun clearLocal() {
        recentWaitlist.invalidate()
        waitlistDao.clear()
        displayStore.clear()
        displayFlow.value = null
    }

    private suspend fun currentRegion(): String = regionRepository.getSelectedCountryCode()

    // Best-effort + chunked: ITAD's /games/prices/v3 takes an array of ids; chunk to stay under any cap and
    // tolerate a failed chunk (those games simply render price-less) rather than blanking the whole list.
    private suspend fun fetchPrices(gameIds: List<String>): PriceFetch {
        val prices = mutableMapOf<String, BundleGamePrice>()
        val failed = mutableSetOf<String>()
        for (chunk in gameIds.chunked(PRICE_BATCH_SIZE)) {
            val fetched = try {
                dealsSource.fetchBundleGamePrices(chunk)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                failed += chunk
                emptyList()
            }
            fetched.forEach { prices[it.gameId] = it }
        }
        return PriceFetch(prices, failed)
    }

    /** The items of the snapshot on screen (or saved) when it was priced for [region]; empty for any other region. */
    private suspend fun lastSnapshotIn(region: String): Map<String, WaitlistDisplayItem> =
        (displayFlow.value ?: displayStore.get())
            ?.takeIf { it.regionCode == region }
            ?.items?.associateBy { it.gameId }
            .orEmpty()

    /** This item's last known price with [entry]'s current details. */
    private fun WaitlistDisplayItem.withEntry(entry: WaitlistEntry) =
        copy(title = entry.title, artwork = entry.artwork, type = entry.type, mature = entry.mature, addedEpochMs = entry.addedEpochMs)

    /** [failedIds] are the games whose price request failed, as opposed to ones that came back without a deal. */
    private data class PriceFetch(val byGameId: Map<String, BundleGamePrice>, val failedIds: Set<String>)

    private fun WaitlistEntry.toDisplayItem(price: BundleGamePrice?): WaitlistDisplayItem =
        WaitlistDisplayItem(
            gameId = gameId,
            title = title,
            artwork = artwork,
            type = type,
            mature = mature,
            addedEpochMs = addedEpochMs,
            bestPriceDenominated = price?.bestPriceDenominated,
            bestRegularDenominated = price?.bestRegularDenominated,
            bestShopName = price?.bestShopName,
            discountPercent = price?.bestCutPercent,
            bestPriceValue = price?.bestPriceValue,
            historicalLowValue = price?.historicalLowValue,
            hasVoucher = price?.bestHasVoucher ?: false,
            isNewHistoricalLow = price?.bestIsNewHistoricalLow ?: false,
            isStoreLow = price?.bestIsStoreLow ?: false,
            platforms = price?.bestPlatforms ?: CopyPlatforms.Unknown,
        )

    override suspend fun toggleWaitlist(gameId: String): RepoUpdateResult {
        val session = authTokenStore.currentSessionId() ?: return RepoUpdateResult.NOT_LOGGED_IN
        return runCatchingLogged(logger) {
            // Remote-first: confirm the ITAD write before mutating Room, so the cache can't drift from remote. The local
            // write is skipped if the account signed out meanwhile.
            recentWaitlist.invalidate()
            if (waitlistDao.contains(gameId)) {
                accountSource.removeFromWaitlist(gameId)
                authTokenStore.ifSessionCurrent(session) { waitlistDao.delete(gameId) }
                // Recorded only after the remote+local write succeeds, so failed toggles aren't counted. The base
                // props (environment/app_version) are merged by the Analytics impl.
                analytics.capture(AnalyticsEvents.WAITLIST_REMOVED, mapOf("game_id" to gameId))
            } else {
                accountSource.addToWaitlist(gameId)
                authTokenStore.ifSessionCurrent(session) { waitlistDao.add(WaitlistGameIdEntry(gameId)) }
                analytics.capture(AnalyticsEvents.WAITLIST_ADDED, mapOf("game_id" to gameId))
            }
            RepoUpdateResult.UPDATED
        }.getOrDefault(RepoUpdateResult.FAILED)
    }
}
