package pm.bam.gamedeals.domain.repositories.waitlist

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import kotlinx.collections.immutable.persistentSetOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.common.exceptions.StorageUnavailableException
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.db.cache.WaitlistGameIdEntry
import pm.bam.gamedeals.domain.db.dao.WaitlistDao
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.BundleGamePrice
import pm.bam.gamedeals.domain.models.CollectionEntry
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.domain.models.IgnoredEntry
import pm.bam.gamedeals.domain.models.ItadNote
import pm.bam.gamedeals.domain.models.ItadNotification
import pm.bam.gamedeals.domain.models.NotificationDetail
import pm.bam.gamedeals.domain.models.NotificationGame
import pm.bam.gamedeals.domain.models.ItadUser
import pm.bam.gamedeals.domain.models.RepoUpdateResult
import pm.bam.gamedeals.domain.models.WaitlistDisplayItem
import pm.bam.gamedeals.domain.models.WaitlistDisplaySnapshot
import pm.bam.gamedeals.domain.models.WaitlistEntry
import pm.bam.gamedeals.domain.RecordingAnalytics
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.domain.source.DealsSource
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.testing.TestingLoggingListener
import pm.bam.gamedeals.domain.repositories.cache.LIBRARY_REUSE_MILLIS
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WaitlistRepositoryTest {

    @Test
    fun logged_out_getWaitlist_clears_and_returns_empty() = runTest {
        val dao = FakeWaitlistDao(initial = listOf("a"))
        val repo = repo(
            FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A"))),
            FakeAuthTokenStore(access = null),
            dao,
            RecordingAnalytics(),
        )
        assertEquals(emptyList(), repo.getWaitlist())
        // Logged out: the cached id set is cleared and the observed set is empty (auth-gated).
        assertEquals(persistentSetOf(), repo.observeWaitlistIds().first())
    }

    @Test
    fun a_waitlist_that_arrives_after_its_account_signed_out_is_not_saved_for_the_next_one() = runTest {
        val auth = FakeAuthTokenStore(access = "token")
        val dao = FakeWaitlistDao()
        val repo = repo(
            FakeAccountSource(waitlist = listOf(WaitlistEntry("alice-game", "A")), onWaitlistFetch = { auth.switchAccount() }),
            auth,
            dao,
        )

        repo.getWaitlist()

        assertEquals(persistentSetOf(), repo.observeWaitlistIds().first())
    }

    @Test
    fun logged_out_toggle_is_a_no_op() = runTest {
        val source = FakeAccountSource()
        val repo = repo(source, FakeAuthTokenStore(access = null), FakeWaitlistDao(), RecordingAnalytics())
        assertEquals(RepoUpdateResult.NOT_LOGGED_IN, repo.toggleWaitlist("a"))
        assertTrue(source.added.isEmpty())
        assertTrue(source.removed.isEmpty())
    }

    @Test
    fun logged_in_getWaitlist_populates_the_id_cache() = runTest {
        val repo = repo(
            FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A"), WaitlistEntry("b", "B"))),
            FakeAuthTokenStore(access = "token"),
            FakeWaitlistDao(),
            RecordingAnalytics(),
        )
        assertEquals(2, repo.getWaitlist().size)
        assertEquals(setOf("a", "b"), repo.observeWaitlistIds().first().toSet())
    }

    @Test
    fun requests_within_30_seconds_share_one_download_and_a_toggle_forces_a_fresh_one() = runTest {
        var now = 0L
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A")))
        val repo = repo(source, FakeAuthTokenStore(access = "token"), FakeWaitlistDao(), clock = Clock { now })

        repo.getWaitlist() // library sync at app start
        now += 2_000
        repo.getWaitlist() // Home recommendations a couple of seconds later
        assertEquals(1, source.waitlistFetches)

        repo.toggleWaitlist("b")
        repo.getWaitlist()
        assertEquals(2, source.waitlistFetches)

        now += LIBRARY_REUSE_MILLIS
        repo.getWaitlist()
        assertEquals(3, source.waitlistFetches)
    }

    @Test
    fun cold_start_observe_reads_the_persisted_id_set_before_any_refresh() = runTest {
        // The id set survives process death, so the heart state is correct without calling getWaitlist.
        val repo = repo(
            FakeAccountSource(),
            FakeAuthTokenStore(access = "token"),
            FakeWaitlistDao(initial = listOf("a", "b")),
            RecordingAnalytics(),
        )
        assertEquals(setOf("a", "b"), repo.observeWaitlistIds().first().toSet())
    }

    @Test
    fun logged_in_toggle_adds_when_absent() = runTest {
        val source = FakeAccountSource()
        val analytics = RecordingAnalytics()
        val repo = repo(source, FakeAuthTokenStore(access = "token"), FakeWaitlistDao(), analytics)

        assertEquals(RepoUpdateResult.UPDATED, repo.toggleWaitlist("a"))

        assertEquals(listOf("a"), source.added)
        assertTrue(repo.observeIsWaitlisted("a").first())
        assertEquals(listOf(AnalyticsEvents.WAITLIST_ADDED), analytics.events)
    }

    @Test
    fun logged_in_toggle_removes_when_present() = runTest {
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A")))
        val analytics = RecordingAnalytics()
        val repo = repo(source, FakeAuthTokenStore(access = "token"), FakeWaitlistDao(), analytics)
        repo.getWaitlist() // seed cache with "a"

        assertEquals(RepoUpdateResult.UPDATED, repo.toggleWaitlist("a"))

        assertEquals(listOf("a"), source.removed)
        assertFalse(repo.observeIsWaitlisted("a").first())
        assertEquals(listOf(AnalyticsEvents.WAITLIST_REMOVED), analytics.events)
    }

    @Test
    fun logged_in_toggle_failure_returns_failed_and_leaves_the_cache_unchanged() = runTest {
        val analytics = RecordingAnalytics()
        val repo = repo(FakeAccountSource(failWrites = true), FakeAuthTokenStore(access = "token"), FakeWaitlistDao(), analytics)

        assertEquals(RepoUpdateResult.FAILED, repo.toggleWaitlist("a"))

        assertFalse(repo.observeIsWaitlisted("a").first())
        assertTrue(analytics.events.isEmpty())
    }

    @Test
    fun refresh_merges_prices_region_and_caches_snapshot() = runTest {
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A"), WaitlistEntry("b", "B")))
        val deals = mock<DealsSource>(MockMode.autoUnit)
        everySuspend { deals.fetchBundleGamePrices(any()) } returns listOf(
            BundleGamePrice(
                gameId = "a", bestShopName = "Steam", bestPriceValue = 9.99, bestPriceDenominated = "€9.99",
                bestCutPercent = 75, bestRegularDenominated = "€39.99", historicalLowValue = 9.99,
                historicalLowDenominated = "€9.99", currency = "EUR", bestPlatforms = CopyPlatforms.of(linux = true, steam = true),
            ),
        )
        val store = FakeWaitlistDisplayStore()
        val repo = repo(source, FakeAuthTokenStore("token"), FakeWaitlistDao(), dealsSource = deals, displayStore = store, region = FakeRegionRepository("DE"))

        repo.refreshWaitlistDisplay()

        val snapshot = repo.observeWaitlistDisplay().first()!!
        assertEquals(2, snapshot.items.size)
        assertEquals(listOf(CopyPlatforms.of(linux = true, steam = true), CopyPlatforms.Unknown), snapshot.items.map { it.platforms })
        assertEquals("DE", snapshot.regionCode)
        assertEquals(snapshot, store.saved)
        val a = snapshot.items.first { it.gameId == "a" }
        assertEquals("€9.99", a.bestPriceDenominated)
        assertEquals(75, a.discountPercent)
        assertTrue(a.isAtHistoricalLow)
        // "b" has no deal in the price result — renders price-less, not dropped.
        val b = snapshot.items.first { it.gameId == "b" }
        assertNull(b.bestPriceDenominated)
        assertFalse(b.hasDeal)
        // Every price request worked, so the Winter Sale guide must not warn about missing prices.
        assertFalse(snapshot.priceFetchIncomplete)
    }

    @Test
    fun a_failed_price_batch_keeps_the_other_batches_and_marks_the_snapshot_incomplete() = runTest {
        val entries = (1..150).map { WaitlistEntry("g$it", "Game $it") }
        val source = FakeAccountSource(waitlist = entries)
        val deals = mock<DealsSource>(MockMode.autoUnit)
        everySuspend { deals.fetchBundleGamePrices(any()) } calls { (ids: List<String>) ->
            if ("g150" in ids) error("second batch failed")
            ids.map {
                BundleGamePrice(
                    gameId = it, bestShopName = "Steam", bestPriceValue = 5.0, bestPriceDenominated = "$5.00",
                    bestCutPercent = 50, bestRegularDenominated = "$10.00", historicalLowValue = 4.0,
                    historicalLowDenominated = "$4.00", currency = "USD",
                )
            }
        }
        val repo = repo(source, FakeAuthTokenStore("token"), FakeWaitlistDao(), dealsSource = deals)

        repo.refreshWaitlistDisplay()

        val snapshot = repo.observeWaitlistDisplay().first()!!
        assertTrue(snapshot.priceFetchIncomplete)
        assertEquals(150, snapshot.items.size)
        assertEquals(100, snapshot.items.count { it.hasDeal })
        assertFalse(snapshot.items.first { it.gameId == "g150" }.hasDeal)
    }

    @Test
    fun a_failed_price_fetch_keeps_each_games_last_known_price_instead_of_blanking_it() = runTest {
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A"), WaitlistEntry("b", "B")))
        val deals = mock<DealsSource>(MockMode.autoUnit)
        var pricesReachable = true
        everySuspend { deals.fetchBundleGamePrices(any()) } calls { (ids: List<String>) ->
            if (!pricesReachable) error("ITAD unreachable")
            ids.map { usdPrice(it, "$5.00") }
        }
        val store = FakeWaitlistDisplayStore()
        val repo = repo(source, FakeAuthTokenStore("token"), FakeWaitlistDao(), dealsSource = deals, displayStore = store)
        repo.refreshWaitlistDisplay()

        pricesReachable = false
        repo.refreshWaitlistDisplay()

        val snapshot = repo.observeWaitlistDisplay().first()!!
        assertEquals(listOf("$5.00", "$5.00"), snapshot.items.map { it.bestPriceDenominated })
        assertTrue(snapshot.priceFetchIncomplete)
        assertEquals(snapshot, store.saved)
    }

    @Test
    fun a_price_that_came_back_with_no_deal_shows_no_price_even_if_one_was_shown_before() = runTest {
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A"), WaitlistEntry("b", "B")))
        val deals = mock<DealsSource>(MockMode.autoUnit)
        var saleOver = false
        everySuspend { deals.fetchBundleGamePrices(any()) } calls { (ids: List<String>) ->
            ids.filter { !saleOver || it == "a" }.map { usdPrice(it, "$5.00") }
        }
        val repo = repo(source, FakeAuthTokenStore("token"), FakeWaitlistDao(), dealsSource = deals)
        repo.refreshWaitlistDisplay()

        saleOver = true
        repo.refreshWaitlistDisplay()

        val snapshot = repo.observeWaitlistDisplay().first()!!
        assertEquals("$5.00", snapshot.items.first { it.gameId == "a" }.bestPriceDenominated)
        assertNull(snapshot.items.first { it.gameId == "b" }.bestPriceDenominated)
        assertFalse(snapshot.priceFetchIncomplete)
    }

    @Test
    fun last_known_prices_from_another_region_are_never_kept() = runTest {
        val source = FakeAccountSource(waitlist = listOf(WaitlistEntry("a", "A")))
        val deals = mock<DealsSource>(MockMode.autoUnit)
        everySuspend { deals.fetchBundleGamePrices(any()) } calls { error("ITAD unreachable") }
        val store = FakeWaitlistDisplayStore().apply {
            saved = WaitlistDisplaySnapshot(items = listOf(WaitlistDisplayItem("a", "A", bestPriceDenominated = "£4.00")), regionCode = "GB")
        }
        val repo = repo(source, FakeAuthTokenStore("token"), FakeWaitlistDao(), dealsSource = deals, displayStore = store, region = FakeRegionRepository("US"))

        repo.refreshWaitlistDisplay()

        assertNull(repo.observeWaitlistDisplay().first()!!.items.single().bestPriceDenominated)
    }

    @Test
    fun refresh_when_logged_out_clears_the_display_cache() = runTest {
        val store = FakeWaitlistDisplayStore().apply {
            saved = WaitlistDisplaySnapshot(regionCode = "US", refreshedAtEpochMs = 1L)
        }
        val repo = repo(FakeAccountSource(), FakeAuthTokenStore(access = null), FakeWaitlistDao(initial = listOf("a")), displayStore = store)

        repo.refreshWaitlistDisplay()

        assertNull(store.saved)
        assertTrue(repo.observeWaitlistDisplay().first()!!.items.isEmpty())
    }

    @Test
    fun a_locked_keychain_leaves_the_display_unread_instead_of_failing_its_collectors() = runTest {
        val store = FakeWaitlistDisplayStore().apply { saved = WaitlistDisplaySnapshot(regionCode = "US", refreshedAtEpochMs = 1L) }
        val auth = FakeAuthTokenStore(access = "token").apply { locked = true }
        val repo = repo(FakeAccountSource(), auth, FakeWaitlistDao(), displayStore = store)

        assertNull(repo.observeWaitlistDisplay().first())

        auth.locked = false
        assertEquals(store.saved, repo.observeWaitlistDisplay().first())
    }

    private fun repo(
        source: ItadAccountSource,
        auth: AuthTokenStore,
        dao: WaitlistDao,
        analytics: Analytics = RecordingAnalytics(),
        dealsSource: DealsSource = mock(MockMode.autoUnit),
        region: RegionRepository = FakeRegionRepository(),
        displayStore: WaitlistDisplayStore = FakeWaitlistDisplayStore(),
        clock: Clock = Clock { 0L },
    ) = WaitlistRepositoryImpl(source, auth, dao, analytics, dealsSource, region, displayStore, clock, TestingLoggingListener())
}

private fun usdPrice(gameId: String, price: String) = BundleGamePrice(
    gameId = gameId, bestShopName = "Steam", bestPriceValue = 5.0, bestPriceDenominated = price,
    bestCutPercent = 50, bestRegularDenominated = "$10.00", historicalLowValue = 4.0,
    historicalLowDenominated = "$4.00", currency = "USD",
)

private class FakeRegionRepository(private val code: String = "US") : RegionRepository {
    override val supportedCountries: List<Country> = listOf(Country(code, code, "EUR"))
    override fun observeSelectedCountry(): Flow<Country> = flowOf(Country(code, code, "EUR"))
    override suspend fun getSelectedCountryCode(): String = code
    override suspend fun setSelectedCountry(country: Country) = Unit
}

private class FakeWaitlistDisplayStore : WaitlistDisplayStore {
    var saved: WaitlistDisplaySnapshot? = null
    override suspend fun get(): WaitlistDisplaySnapshot? = saved
    override suspend fun replace(snapshot: WaitlistDisplaySnapshot) { saved = snapshot }
    override suspend fun clear() { saved = null }
}

internal class FakeAccountSource(
    private val waitlist: List<WaitlistEntry> = emptyList(),
    private val collection: List<CollectionEntry> = emptyList(),
    private val ignored: List<IgnoredEntry> = emptyList(),
    private val failWrites: Boolean = false,
    private val onWaitlistFetch: () -> Unit = {},
) : ItadAccountSource {
    val added = mutableListOf<String>()
    val removed = mutableListOf<String>()
    var waitlistFetches = 0
    var collectionFetches = 0

    private fun write(into: MutableList<String>, gameId: String) {
        if (failWrites) throw IllegalStateException("offline")
        into += gameId
    }

    override suspend fun getUserInfo(): ItadUser = ItadUser("user")
    override suspend fun getWaitlist(): List<WaitlistEntry> = waitlist.also {
        waitlistFetches++
        onWaitlistFetch()
    }
    override suspend fun addToWaitlist(gameId: String) = write(added, gameId)
    override suspend fun removeFromWaitlist(gameId: String) = write(removed, gameId)
    override suspend fun getCollection(): List<CollectionEntry> = collection.also { collectionFetches++ }
    override suspend fun addToCollection(gameId: String) = write(added, gameId)
    override suspend fun removeFromCollection(gameId: String) = write(removed, gameId)
    override suspend fun getNotifications(): List<ItadNotification> = emptyList()
    override suspend fun markNotificationRead(id: String) = Unit
    override suspend fun markAllNotificationsRead() = Unit
    override suspend fun getWaitlistNotificationGames(id: String): List<NotificationGame> = emptyList()
    override suspend fun getWaitlistNotificationDetail(id: String): NotificationDetail = NotificationDetail(id, emptyList())
    override suspend fun getIgnored(): List<IgnoredEntry> = ignored
    override suspend fun addToIgnored(gameId: String) = write(added, gameId)
    override suspend fun removeFromIgnored(gameId: String) = write(removed, gameId)
    override suspend fun getNotes(): List<ItadNote> = emptyList()
    override suspend fun setNote(gameId: String, note: String) = Unit
    override suspend fun removeNote(gameId: String) = Unit
}

internal class FakeAuthTokenStore(private var access: String?) : AuthTokenStore {
    private var sessionId = "s1"

    /** The user signs out and another account signs in. */
    fun switchAccount() {
        sessionId = "s2"
        access = "other-token"
    }

    /** Reads throw, as the iOS Keychain does before first unlock. */
    var locked = false

    override suspend fun currentSessionId(): String? {
        if (locked) throw StorageUnavailableException("auth", "locked")
        return access?.let { sessionId }
    }
    override fun observeAuthState(): Flow<AuthState> =
        flowOf(if (access != null) AuthState.LoggedIn("user") else AuthState.LoggedOut)
    override suspend fun getAccessToken(): String? = access
    override suspend fun getRefreshToken(): String? = null
    override suspend fun getUsername(): String? = null
    override suspend fun getExpiresAtEpochMs(): Long = 0L
    override suspend fun getScopeVersion(): Int = 0
    override suspend fun saveTokens(accessToken: String, refreshToken: String, expiresAtEpochMs: Long, username: String, scopeVersion: Int) = Unit
    override suspend fun updateUsername(username: String) = Unit
    override suspend fun clear() = Unit
}

/** In-memory [WaitlistDao] backed by a reactive [MutableStateFlow] so `observeAll()` emits on every change. */
internal class FakeWaitlistDao(initial: List<String> = emptyList()) : WaitlistDao {
    private val rows = MutableStateFlow(initial.map { WaitlistGameIdEntry(it) })
    override fun observeAll(): Flow<List<WaitlistGameIdEntry>> = rows
    override suspend fun contains(gameId: String): Boolean = rows.value.any { it.gameId == gameId }
    override suspend fun add(vararg entries: WaitlistGameIdEntry) {
        rows.value = (rows.value + entries).distinctBy { it.gameId }
    }
    override suspend fun delete(gameId: String) { rows.value = rows.value.filterNot { it.gameId == gameId } }
    override suspend fun clear() { rows.value = emptyList() }
}
