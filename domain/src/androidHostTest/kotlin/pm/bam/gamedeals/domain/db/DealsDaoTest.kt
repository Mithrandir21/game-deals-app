package pm.bam.gamedeals.domain.db

import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import pm.bam.gamedeals.domain.models.Deal

/** The cached store deals that Home and the store pages read, against the real SQL. */
class DealsDaoTest {

    private val db = testDomainDatabase()
    private val dao = db.getDealsDao()

    @After
    fun tearDown() = db.close()

    @Test
    fun store_deals_are_only_that_stores_in_that_region_best_saving_first() = runTest {
        dao.addDeals(
            deal("a", storeID = 1, country = "US", savings = 20.0),
            deal("b", storeID = 1, country = "US", savings = 75.0),
            deal("c", storeID = 2, country = "US", savings = 90.0),
            deal("d", storeID = 1, country = "GB", savings = 95.0),
        )

        assertEquals(listOf("b", "a"), dao.getStoreDeals(1, "US").map { it.dealID })
        assertEquals(listOf("b"), dao.getStoreDeals(1, "US", limit = 1).map { it.dealID })
        assertEquals(listOf("d"), dao.getStoreDeals(1, "GB").map { it.dealID })
    }

    @Test
    fun clearing_a_store_leaves_other_stores_and_regions() = runTest {
        dao.addDeals(
            deal("a", storeID = 1, country = "US"),
            deal("b", storeID = 2, country = "US"),
            deal("c", storeID = 1, country = "GB"),
        )

        dao.clearDealsForStore(storeId = 1, country = "US")

        assertEquals(emptyList<String>(), dao.getStoreDeals(1, "US").map { it.dealID })
        assertEquals(listOf("b"), dao.getStoreDeals(2, "US").map { it.dealID })
        assertEquals(listOf("c"), dao.getStoreDeals(1, "GB").map { it.dealID })
    }

    @Test
    fun a_refreshed_deal_replaces_the_old_price() = runTest {
        dao.addDeals(deal("a", storeID = 1, country = "US", salePrice = 9.99))
        dao.addDeals(deal("a", storeID = 1, country = "US", salePrice = 4.99))

        assertEquals(listOf(4.99), dao.getStoreDeals(1, "US").map { it.salePriceValue })
    }

    @Test
    fun observers_see_new_deals_arrive() = runTest {
        val updates = dao.observeStoreDeals(1, "US").produceIn(backgroundScope)
        assertEquals(emptyList<String>(), updates.receive().map { it.dealID })

        dao.addDeals(deal("a", storeID = 1, country = "US"))

        assertEquals(listOf("a"), updates.receive().map { it.dealID })
    }

    private fun deal(id: String, storeID: Int, country: String, savings: Double = 50.0, salePrice: Double = 5.0) = Deal(
        dealID = id,
        title = "Game $id",
        storeID = storeID,
        gameID = "g-$id",
        salePriceValue = salePrice,
        salePriceDenominated = "$salePrice",
        normalPriceValue = 10.0,
        normalPriceDenominated = "10.00",
        isOnSale = true,
        savings = savings,
        country = country,
    )
}
