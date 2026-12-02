package pm.bam.gamedeals.domain.repositories.collection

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
import pm.bam.gamedeals.domain.db.cache.CollectionGameIdEntry
import pm.bam.gamedeals.domain.db.dao.CollectionDao
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.CollectionEntry
import pm.bam.gamedeals.domain.models.RepoUpdateResult
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.logging.runCatchingLogged

/**
 * The user's ITAD collection (epic #219, Phase 2). Backed by [ItadAccountSource] over a Room-persisted
 * **gameId set** ([CollectionDao]) for reactive UI (ITAD caching strategy, Phase 7a, #268) — see
 * [WaitlistRepository][pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository] for the shape.
 * [getCollection] is the remote-as-truth reconcile; [toggleCollection] is **remote-first**; the observed
 * set is auth-gated and cleared on logout. All writes are login-gated (no-op when logged out).
 */
interface CollectionRepository {
    fun observeCollectionIds(): Flow<ImmutableSet<String>>
    fun observeIsCollected(gameId: String): Flow<Boolean>
    suspend fun getCollection(): List<CollectionEntry>
    suspend fun toggleCollection(gameId: String): RepoUpdateResult

    /**
     * The enriched collection snapshot (title/art/type/added — no price; the games are owned). Emits the
     * persisted cache first, then each [refreshCollectionDisplay] result. Null until a snapshot exists.
     */
    fun observeCollectionDisplay(): Flow<List<CollectionEntry>?>

    /** Reconciles the collection from remote (also refreshing the id set) and persists the display snapshot. */
    suspend fun refreshCollectionDisplay()

    /** Wipes the locally-cached id set + display snapshot (no remote call) — used to clear the row on logout. */
    suspend fun clearLocal()
}

internal class CollectionRepositoryImpl(
    private val accountSource: ItadAccountSource,
    private val authTokenStore: AuthTokenStore,
    private val collectionDao: CollectionDao,
    private val analytics: Analytics,
    private val displayStore: CollectionDisplayStore,
    private val clock: Clock,
    private val logger: Logger,
) : CollectionRepository {

    private val displayFlow = MutableStateFlow<List<CollectionEntry>?>(null)

    // App start asks for the collection from several places within seconds (library sync, Home recommendations); one fetch serves them.
    private val recentCollection = RecentResult<List<CollectionEntry>>(clock, LIBRARY_REUSE_MILLIS)

    override fun observeCollectionIds(): Flow<ImmutableSet<String>> =
        combine(authTokenStore.observeAuthState(), collectionDao.observeAll()) { authState, rows ->
            if (authState is AuthState.LoggedIn) rows.map { it.gameId }.toImmutableSet() else persistentSetOf()
        }

    override fun observeIsCollected(gameId: String): Flow<Boolean> =
        observeCollectionIds().map { gameId in it }

    override fun observeCollectionDisplay(): Flow<List<CollectionEntry>?> =
        displayFlow.onStart {
            if (displayFlow.value != null) return@onStart
            // Only the signed-in session's list: a read that a sign-out overtakes must not bring the old one back.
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

    override suspend fun getCollection(): List<CollectionEntry> {
        val session = authTokenStore.currentSessionId()
        if (session == null) {
            recentCollection.invalidate()
            collectionDao.clear()
            return emptyList()
        }
        return recentCollection.get(key = session) {
            accountSource.getCollection().also { entries ->
                // A list that arrives after its account signed out is dropped, not saved for the next one.
                authTokenStore.ifSessionCurrent(session) { collectionDao.replaceAll(entries.map { it.gameId }) }
            }
        }
    }

    override suspend fun refreshCollectionDisplay() {
        val session = authTokenStore.currentSessionId()
        val entries = getCollection()
        if (session == null || entries.isEmpty()) {
            displayStore.clear()
            displayFlow.value = emptyList()
            return
        }
        authTokenStore.ifSessionCurrent(session) {
            displayStore.replace(entries)
            displayFlow.value = entries
        }
    }

    override suspend fun clearLocal() {
        recentCollection.invalidate()
        collectionDao.clear()
        displayStore.clear()
        displayFlow.value = null
    }

    override suspend fun toggleCollection(gameId: String): RepoUpdateResult {
        val session = authTokenStore.currentSessionId() ?: return RepoUpdateResult.NOT_LOGGED_IN
        return runCatchingLogged(logger) {
            // Remote-first: confirm the ITAD write before mutating Room, skipped if the account signed out meanwhile.
            recentCollection.invalidate()
            if (collectionDao.contains(gameId)) {
                accountSource.removeFromCollection(gameId)
                authTokenStore.ifSessionCurrent(session) { collectionDao.delete(gameId) }
                analytics.capture(AnalyticsEvents.COLLECTION_REMOVED, mapOf("game_id" to gameId))
            } else {
                accountSource.addToCollection(gameId)
                authTokenStore.ifSessionCurrent(session) { collectionDao.add(CollectionGameIdEntry(gameId)) }
                analytics.capture(AnalyticsEvents.COLLECTION_ADDED, mapOf("game_id" to gameId))
            }
            RepoUpdateResult.UPDATED
        }.getOrDefault(RepoUpdateResult.FAILED)
    }
}
