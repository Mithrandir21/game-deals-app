package pm.bam.gamedeals.domain.db

import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import pm.bam.gamedeals.domain.db.cache.BundlesCacheEntry
import pm.bam.gamedeals.domain.db.cache.DealDetailsCacheEntry
import pm.bam.gamedeals.domain.db.cache.GameDetailsCacheEntry
import pm.bam.gamedeals.domain.db.cache.PriceHistoryCacheEntry
import pm.bam.gamedeals.domain.db.cache.StatsRankingsCacheEntry

/**
 * The response caches behind game pages, price history, bundles and rankings. Prices differ by region, so a cached
 * reply must only ever be served for the region it was fetched in, and cleanup must drop only what has expired.
 */
class CacheDaosTest {

    private val db = testDomainDatabase()

    @After
    fun tearDown() = db.close()

    @Test
    fun game_details_are_kept_per_region() = runTest {
        val dao = db.getGameDetailsCacheDao()
        dao.upsert(GameDetailsCacheEntry(gameId = "g", country = "US", json = "us", expires = 10))
        dao.upsert(GameDetailsCacheEntry(gameId = "g", country = "GB", json = "gb", expires = 10))

        assertEquals("us", dao.get("g", "US")?.json)
        assertEquals("gb", dao.get("g", "GB")?.json)
        assertNull(dao.get("g", "DE"))
    }

    @Test
    fun deal_details_are_kept_per_region_and_a_refetch_replaces_the_old_reply() = runTest {
        val dao = db.getDealDetailsCacheDao()
        dao.upsert(DealDetailsCacheEntry(dealId = "d", country = "US", json = "old", expires = 10))
        dao.upsert(DealDetailsCacheEntry(dealId = "d", country = "US", json = "new", expires = 20))

        assertEquals("new", dao.get("d", "US")?.json)
        assertNull(dao.get("d", "GB"))
    }

    @Test
    fun price_history_is_kept_per_region_and_cleaned_by_fetch_time() = runTest {
        val dao = db.getPriceHistoryCacheDao()
        dao.upsert(PriceHistoryCacheEntry(gameId = "g", country = "US", json = "old", fetchedAt = 5, expires = 1_000))
        dao.upsert(PriceHistoryCacheEntry(gameId = "g", country = "GB", json = "fresh", fetchedAt = 50, expires = 1))

        dao.deleteFetchedBefore(threshold = 50)

        assertNull(dao.get("g", "US"))
        assertEquals("fresh", dao.get("g", "GB")?.json)
    }

    @Test
    fun cleanup_drops_entries_that_expired_before_the_threshold_and_keeps_the_rest() = runTest {
        val dao = db.getGameDetailsCacheDao()
        dao.upsert(GameDetailsCacheEntry(gameId = "expired", country = "US", json = "", expires = 99))
        dao.upsert(GameDetailsCacheEntry(gameId = "boundary", country = "US", json = "", expires = 100))
        dao.upsert(GameDetailsCacheEntry(gameId = "fresh", country = "US", json = "", expires = 101))

        dao.deleteExpiredBefore(threshold = 100)

        assertNull(dao.get("expired", "US"))
        assertEquals("boundary", dao.get("boundary", "US")?.gameId)
        assertEquals("fresh", dao.get("fresh", "US")?.gameId)
    }

    @Test
    fun bundles_and_rankings_are_kept_per_region() = runTest {
        val bundles = db.getBundlesCacheDao()
        bundles.upsert(BundlesCacheEntry(country = "US", json = "us", fetchedAt = 1, expires = 10))
        assertEquals("us", bundles.get("US")?.json)
        assertNull(bundles.get("GB"))

        val rankings = db.getStatsRankingsCacheDao()
        rankings.upsert(StatsRankingsCacheEntry(rankingType = "popular", country = "US", json = "us", fetchedAt = 1, expires = 10))
        rankings.upsert(StatsRankingsCacheEntry(rankingType = "popular", country = "GB", json = "gb", fetchedAt = 1, expires = 10))
        assertEquals("gb", rankings.get("popular", "GB")?.json)
        assertNull(rankings.get("collected", "US"))
    }
}
