package pm.bam.gamedeals.remote.itad

import com.skydoves.sandwich.getOrThrow
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.content.TextContent
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.domain.models.DEFAULT_COUNTRY
import pm.bam.gamedeals.domain.models.thumbnail
import pm.bam.gamedeals.domain.models.DealFlag
import pm.bam.gamedeals.domain.models.DealsFilter
import pm.bam.gamedeals.domain.models.DealsQuery
import pm.bam.gamedeals.domain.models.DealsSortDirection
import pm.bam.gamedeals.domain.models.DealsSortField
import pm.bam.gamedeals.domain.models.ProductType
import pm.bam.gamedeals.domain.models.ReleaseWindow
import pm.bam.gamedeals.domain.models.SUPPORTED_COUNTRIES
import pm.bam.gamedeals.domain.models.SearchParameters
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.remote.exceptions.RemoteExceptionTransformer
import pm.bam.gamedeals.remote.itad.api.ItadBundlesApi
import pm.bam.gamedeals.remote.itad.api.ItadDealsApi
import pm.bam.gamedeals.remote.itad.api.ItadGamesApi
import pm.bam.gamedeals.remote.itad.api.ItadShopsApi
import pm.bam.gamedeals.remote.itad.models.RemoteItadDealsRequest
import pm.bam.gamedeals.remote.itad.logic.ITAD_HOST
import pm.bam.gamedeals.remote.itad.logic.ITAD_MAX_RETRY_AFTER_SECONDS
import pm.bam.gamedeals.remote.itad.logic.itadHttpClient
import pm.bam.gamedeals.remote.logic.RemoteBuildType
import pm.bam.gamedeals.remote.logic.RemoteBuildUtil
import pm.bam.gamedeals.testing.TestingLoggingListener
import pm.bam.gamedeals.testing.mockHttpClient
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * HTTP-level coverage for [ItadSourceImpl] and the ITAD `*Api` classes, driven against a
 * [MockEngine] so paths, query parameters, POST bodies, JSON decoding and the DTO→ITAD-shaped-model
 * mapping are exercised end-to-end. MockEngine routes by path; recorded requests are asserted to
 * verify wiring. [RemoteExceptionTransformer] is the identity transform here.
 */
@OptIn(ExperimentalSerializationApi::class)
class ItadSourceImplTest {

    private val logger: Logger = TestingLoggingListener()
    private val recordedRequests = mutableListOf<HttpRequestData>()
    private lateinit var impl: ItadSourceImpl

    // The source reads the country from [RegionRepository]; the tests assert `country=US`, so the fake
    // always reports US.
    private val regionRepository = object : RegionRepository {
        override val supportedCountries: List<Country> = SUPPORTED_COUNTRIES
        override fun observeSelectedCountry(): Flow<Country> = flowOf(DEFAULT_COUNTRY)
        override suspend fun getSelectedCountryCode(): String = "US"
        override suspend fun setSelectedCountry(country: Country) = Unit
    }

    private val decodeJson = Json { ignoreUnknownKeys = true }

    // `/deals/v2` is now a POST whose params/filter live in the JSON body (not the URL); decode the last
    // recorded deals request's body so tests can assert what was actually sent server-side.
    private fun dealsRequestBody(): RemoteItadDealsRequest {
        val request = recordedRequests.last { it.url.encodedPath == "/deals/v2" }
        return decodeJson.decodeFromString((request.body as TextContent).text)
    }

    @BeforeTest
    fun setUp() {
        recordedRequests.clear()

        val json = Json { ignoreUnknownKeys = true }

        val httpClient = mockHttpClient(json) { request ->
            recordedRequests += request
            val body = when (request.url.encodedPath) {
                "/service/shops/v1" -> SHOPS_BODY
                "/deals/v2" -> DEALS_BODY
                "/games/prices/v3" -> PRICES_BODY
                "/games/history/v2" -> HISTORY_BODY
                "/games/search/v1" -> SEARCH_BODY
                "/games/lookup/v1" -> LOOKUP_BODY
                "/games/info/v2" -> INFO_BODY
                "/bundles/v1" -> BUNDLES_BODY
                "/games/bundles/v2" -> BUNDLES_BODY
                else -> ""
            }
            respond(
                content = body,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }

        impl = ItadSourceImpl(
            logger = logger,
            shopsApi = ItadShopsApi(httpClient),
            dealsApi = ItadDealsApi(httpClient),
            gamesApi = ItadGamesApi(httpClient),
            bundlesApi = ItadBundlesApi(httpClient),
            remoteExceptionTransformer = RemoteExceptionTransformer { it },
            regionRepository = regionRepository,
        )
    }

    @Test
    fun fetchStores_maps_shop_id_and_name() = runTest {
        val stores = impl.fetchStores()

        assertEquals(1, stores.size)
        assertEquals(61, stores.first().storeID)
        assertEquals("Steam", stores.first().storeName)
        assertEquals("/service/shops/v1", recordedRequests.single().url.encodedPath)
        assertEquals("US", recordedRequests.single().url.parameters["country"])
    }

    @Test
    fun fetchItadDeals_maps_the_singular_deal_per_game_from_the_envelope() = runTest {
        val deals = impl.fetchItadDeals(country = "US")

        assertEquals(1, deals.size)
        val deal = deals.first()
        assertEquals("uuid-1", deal.gameId)
        assertEquals("Halo", deal.gameTitle)
        assertEquals(61, deal.shop.id)
        assertEquals(9.99, deal.price.amount)
        assertEquals("USD", deal.price.currency)
        assertEquals(50, deal.cutPercent)
        assertEquals("https://store/halo", deal.url)
        assertEquals("halo-banner300.png", deal.artwork.thumbnail) // prioritized banner300 over boxart
        assertTrue(deal.isLowestEver) // flag "N" (new historical low)
        assertTrue(deal.isNewHistoricalLow) // "N" is specifically a *new* low
        assertFalse(deal.isStoreLow)
        assertTrue(deal.hasVoucher) // voucher code present on the entry

        val recorded = recordedRequests.single().url
        assertEquals("/deals/v2", recorded.encodedPath)
        assertEquals("US", dealsRequestBody().country)
        assertEquals(listOf(1, 2, 3), dealsRequestBody().filter?.type) // game-like baseline always applied
    }

    @Test
    fun fetchDeals_query_passes_sort_shops_offset_and_maps_to_domain() = runTest {
        val deals = impl.fetchDeals(
            DealsQuery(sortField = DealsSortField.PriceCut, sortDirection = DealsSortDirection.Descending, shopIds = listOf(61, 16), offset = 30, limit = 30)
        )

        assertEquals(1, deals.size)
        val deal = deals.first()
        assertEquals("uuid-1", deal.gameID)
        assertEquals("Halo", deal.title)
        assertEquals(61, deal.storeID)
        assertTrue(deal.isLowestEver) // mapped from the /deals/v2 deal flag "N"
        assertTrue(deal.isNewHistoricalLow)
        assertTrue(deal.hasVoucher)

        assertEquals("/deals/v2", recordedRequests.single().url.encodedPath)
        val request = dealsRequestBody()
        assertEquals("US", request.country) // applied from RegionRepository
        assertEquals("-cut", request.sort)
        assertEquals(listOf(61, 16), request.shops)
        assertEquals(30, request.offset)
        assertEquals(30, request.limit)
        assertNull(request.mature) // mature omitted unless opted in
        // Even with no user filter, every /deals/v2 request constrains type to the game-like products
        // (Game/DLC/Bundle = 1/2/3) so software/hardware never appear; no other dimension is set.
        val filter = assertNotNull(request.filter)
        assertEquals(listOf(1, 2, 3), filter.type)
        assertNull(filter.cut)
        assertNull(filter.price)
        assertNull(filter.drm)
        assertNull(filter.flag)
        assertNull(filter.steamPerc)
        assertNull(filter.releaseDays)
        assertNull(filter.releaseYear)
    }

    @Test
    fun fetchDeals_query_omits_shops_when_no_shop_filter() = runTest {
        impl.fetchDeals(DealsQuery(sortField = DealsSortField.Price, sortDirection = DealsSortDirection.Ascending, shopIds = emptyList()))

        assertEquals("/deals/v2", recordedRequests.single().url.encodedPath)
        val request = dealsRequestBody()
        assertEquals("price", request.sort) // ascending = bare token
        assertNull(request.shops)
    }

    @Test
    fun fetchDeals_query_sends_mature_only_when_opted_in() = runTest {
        impl.fetchDeals(DealsQuery(sortField = DealsSortField.Hottest, sortDirection = DealsSortDirection.Descending, mature = true))

        val request = dealsRequestBody()
        assertEquals("-hot", request.sort)
        assertEquals(true, request.mature)
    }

    @Test
    fun fetchDeals_composes_descending_and_ascending_tokens_for_hyphenated_fields() = runTest {
        impl.fetchDeals(DealsQuery(sortField = DealsSortField.MetacriticUser, sortDirection = DealsSortDirection.Descending))
        assertEquals("-metacritic-user", dealsRequestBody().sort) // descending prefixes a single '-'

        impl.fetchDeals(DealsQuery(sortField = DealsSortField.MetacriticUser, sortDirection = DealsSortDirection.Ascending))
        assertEquals("metacritic-user", dealsRequestBody().sort) // ascending = bare hyphenated token
    }

    @Test
    fun fetchDeals_maps_the_filter_into_the_post_body() = runTest {
        impl.fetchDeals(
            DealsQuery(
                sortField = DealsSortField.PriceCut,
                sortDirection = DealsSortDirection.Descending,
                filter = DealsFilter(
                    minCutPercent = 75,
                    maxPrice = 10.0,
                    types = setOf(ProductType.Game, ProductType.Dlc),
                    drmFree = true,
                    flag = DealFlag.NewLow,
                    minSteamPercent = 80,
                    release = ReleaseWindow.NewLast90,
                ),
            )
        )

        val filter = assertNotNull(dealsRequestBody().filter)
        assertEquals(75, filter.cut?.min)
        assertEquals(100, filter.cut?.max)
        assertEquals(10.0, filter.price?.max)
        assertNull(filter.price?.min)
        assertEquals(listOf(1, 2), filter.type) // Game=1, Dlc=2 (sorted)
        assertEquals(listOf(1000), filter.drm) // DRM-free sentinel
        assertEquals("N", filter.flag)
        assertEquals(80, filter.steamPerc?.min)
        assertEquals(90, filter.releaseDays) // NewLast90 -> releaseDays
        assertNull(filter.releaseYear)
    }

    // ITAD's `platform` filter, tried live on 24 Dec 2026: 100 of 100 deals listed the system asked for.
    @Test
    fun fetchDeals_asks_for_mac_deals_only_when_told_to_and_keeps_the_users_filter() = runTest {
        impl.fetchDeals(DealsQuery(filter = DealsFilter(minCutPercent = 50), macOnly = true))
        val filter = assertNotNull(dealsRequestBody().filter)
        assertEquals(listOf(2), filter.platform)
        assertEquals(50, filter.cut?.min)
        assertEquals(listOf(1, 2, 3), filter.type)

        impl.fetchDeals(DealsQuery(filter = DealsFilter(minCutPercent = 50)))
        assertNull(dealsRequestBody().filter?.platform)
    }

    @Test
    fun fetchDeals_release_windows_map_to_bounded_releaseYear() = runTest {
        impl.fetchDeals(DealsQuery(filter = DealsFilter(release = ReleaseWindow.ThisYear)))
        val thisYear = assertNotNull(dealsRequestBody().filter?.releaseYear)
        assertNotNull(thisYear.min)
        assertEquals(thisYear.min, thisYear.max) // "this year": min == max == current year

        recordedRequests.clear()
        impl.fetchDeals(DealsQuery(filter = DealsFilter(release = ReleaseWindow.TwoPlusYears)))
        val older = assertNotNull(dealsRequestBody().filter?.releaseYear)
        assertNull(older.min) // open lower bound
        assertNotNull(older.max) // bounded above (current year - 2)
    }

    @Test
    fun fetchGamePrices_maps_history_low_and_deals() = runTest {
        val prices = impl.fetchGamePrices(listOf("uuid-1"), country = "US")

        assertEquals(1, prices.size)
        assertEquals("uuid-1", prices.first().gameId)
        assertEquals(4.99, prices.first().historyLowAll?.amount)
        assertEquals(1, prices.first().deals.size)
        assertEquals(35, prices.first().deals.first().shop.id)
        assertEquals(63, prices.first().deals.first().cutPercent)
        assertEquals("/games/prices/v3", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun fetchItadPriceHistory_maps_entries_and_filters_rows_without_a_deal() = runTest {
        val history = impl.fetchItadPriceHistory("uuid-1")

        // Two rows in the fixture; the second has a null deal and is dropped.
        assertEquals(1, history.size)
        assertEquals("2026-01-01T00:00:00Z", history.first().timestamp)
        assertEquals(5.99, history.first().price.amount)
        assertEquals(70, history.first().cutPercent)
        assertEquals("/games/history/v2", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun fetchPriceHistory_maps_to_domain_points_sorted_oldest_first() = runTest {
        val history = impl.fetchPriceHistory("uuid-1")

        assertEquals("uuid-1", history.gameID)
        // The null-deal row is dropped; the remaining row becomes one domain point.
        assertEquals(1, history.points.size)
        val point = history.points.first()
        assertEquals(1767225600000L, point.timestampEpochMs) // 2026-01-01T00:00:00Z
        assertEquals(5.99, point.priceValue)
        assertEquals("$5.99", point.priceDenominated)
        assertEquals("/games/history/v2", recordedRequests.single().url.encodedPath)
        assertEquals("US", recordedRequests.single().url.parameters["country"])
        // A null `since` is anchored at the epoch so ITAD returns the full log (not its 3-month default).
        assertEquals("1970-01-01T00:00:00Z", recordedRequests.single().url.parameters["since"])
    }

    @Test
    fun fetchPriceHistory_passes_an_incremental_since_as_an_iso_instant() = runTest {
        impl.fetchPriceHistory("uuid-1", since = 1767225600000L) // 2026-01-01T00:00:00Z

        assertEquals("2026-01-01T00:00:00Z", recordedRequests.single().url.parameters["since"])
    }

    @Test
    fun fetchBundles_maps_array_with_cheapest_price_and_union_of_tier_games() = runTest {
        val bundles = impl.fetchBundles()

        assertEquals(1, bundles.size)
        val bundle = bundles.first()
        assertEquals(16232, bundle.id)
        assertEquals("Humble Choice (June 2026)", bundle.title)
        assertEquals("Humble Bundle", bundle.storeName)
        assertEquals("https://humble.example/c/123", bundle.url)
        assertEquals(8, bundle.gameCount)
        assertEquals("$14.99", bundle.priceDenominated) // cheapest of the two tiers
        assertEquals(2, bundle.games.size) // union across both tiers
        assertEquals("Construction Simulator", bundle.games.first().title)
        assertEquals("cs-box.png", bundle.games.first().artwork.thumbnail)
        assertEquals("/bundles/v1", recordedRequests.single().url.encodedPath)
        assertEquals("US", recordedRequests.single().url.parameters["country"])
        assertEquals("50", recordedRequests.single().url.parameters["limit"]) // ITAD's default is only 20
        assertEquals("true", recordedRequests.single().url.parameters["mature"]) // else ITAD drops adult bundles
    }

    @Test
    fun fetchBundles_pages_until_a_short_page() = runTest {
        val json = Json { ignoreUnknownKeys = true }
        val client = mockHttpClient(json) { request ->
            recordedRequests += request
            // A full first page of 50, then one more bundle on the second.
            val ids = if (request.url.parameters["offset"] == "0") 1..50 else 51..51
            respond(
                content = ids.joinToString(prefix = "[", postfix = "]") { id ->
                    """{"id": $id, "title": "Bundle $id", "url": "https://b/$id", "tiers": [{"games": [{"id": "g$id", "title": "Game $id", "type": "game"}]}]}"""
                },
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val localImpl = ItadSourceImpl(
            logger = logger,
            shopsApi = ItadShopsApi(client),
            dealsApi = ItadDealsApi(client),
            gamesApi = ItadGamesApi(client),
            bundlesApi = ItadBundlesApi(client),
            remoteExceptionTransformer = RemoteExceptionTransformer { it },
            regionRepository = regionRepository,
        )

        val bundles = localImpl.fetchBundles()

        assertEquals((1..51).toList(), bundles.map { it.id })
        assertEquals(listOf("0", "50"), recordedRequests.map { it.url.parameters["offset"] })
    }

    @Test
    fun fetchBundles_preserves_tier_structure_and_metadata() = runTest {
        val bundle = impl.fetchBundles().first()

        assertEquals(2, bundle.tiers.size)
        assertEquals("$14.99", bundle.tiers[0].priceDenominated)
        assertEquals(14.99, bundle.tiers[0].priceValue)
        assertEquals(listOf("g1"), bundle.tiers[0].games.map { it.id })
        assertEquals("Construction Simulator", bundle.tiers[0].games.first().title)
        assertEquals("$24.99", bundle.tiers[1].priceDenominated)
        assertEquals(listOf("g2"), bundle.tiers[1].games.map { it.id })
        // Headline price + raw value = cheapest tier; metadata carried through.
        assertEquals(14.99, bundle.priceValue)
        assertEquals("https://isthereanydeal.com/bundles/16232", bundle.details)
        assertFalse(bundle.isMature)
        assertNotNull(bundle.publishEpochMs) // "2026-06-02T20:57:58+02:00" parsed
    }

    @Test
    fun fetchBundles_drops_bundles_left_with_no_games_after_stripping_software() = runTest {
        val json = Json { ignoreUnknownKeys = true }
        val client = mockHttpClient(json) { request ->
            recordedRequests += request
            respond(
                content = if (request.url.encodedPath == "/bundles/v1") MIXED_BUNDLES_BODY else "",
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val localImpl = ItadSourceImpl(
            logger = logger,
            shopsApi = ItadShopsApi(client),
            dealsApi = ItadDealsApi(client),
            gamesApi = ItadGamesApi(client),
            bundlesApi = ItadBundlesApi(client),
            remoteExceptionTransformer = RemoteExceptionTransformer { it },
            regionRepository = regionRepository,
        )

        val bundles = localImpl.fetchBundles()

        // Bundle 100 keeps its one real game; bundle 101 is software-only → stripped to empty → dropped.
        assertEquals(listOf(100), bundles.map { it.id })
        assertEquals(listOf("g1"), bundles.single().games.map { it.id })
    }

    @Test
    fun fetchBundleGamePrices_maps_best_deal_and_all_time_low() = runTest {
        val prices = impl.fetchBundleGamePrices(listOf("uuid-1"))

        assertEquals(1, prices.size)
        val price = prices.first()
        assertEquals("uuid-1", price.gameId)
        assertEquals("GOG", price.bestShopName)
        assertEquals(7.49, price.bestPriceValue)
        assertEquals("$7.49", price.bestPriceDenominated)
        assertEquals(63, price.bestCutPercent)
        assertEquals(4.99, price.historicalLowValue)
        assertEquals("$4.99", price.historicalLowDenominated)
        assertEquals("USD", price.currency)
        // The best deal's flag "H" (at its all-time low, not new) reaches Discover, ranked Home rows and bundles as an H.
        assertTrue(price.bestIsLowestEver)
        assertFalse(price.bestIsNewHistoricalLow)
        assertFalse(price.bestIsStoreLow)
        assertEquals("/games/prices/v3", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun fetchBundleGamePrices_short_circuits_on_empty_ids() = runTest {
        val prices = impl.fetchBundleGamePrices(emptyList())

        assertTrue(prices.isEmpty())
        assertTrue(recordedRequests.isEmpty()) // no HTTP call for an empty id list
    }

    @Test
    fun searchGames_maps_results() = runTest {
        val results = impl.searchGames("halo")

        assertEquals(1, results.size)
        assertEquals("uuid-1", results.first().id)
        assertEquals("Halo", results.first().title)
        assertEquals("banner400.png", results.first().artwork.thumbnail) // prioritized banner400 over boxart
        assertEquals("/games/search/v1", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun searchGames_keeps_only_game_like_results() = runTest {
        // SEARCH_BODY carries a game-typed entry + a null-typed (software) + an unknown-typed entry; the
        // allow-list keeps only the game-like one.
        val results = impl.searchGames("editor")

        assertEquals(listOf("uuid-1"), results.map { it.id })
        assertEquals("/games/search/v1", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun lookupBySteamAppId_maps_game_and_carries_the_queried_appid() = runTest {
        val result = impl.lookupBySteamAppId(1240)

        assertNotNull(result)
        assertEquals("uuid-1", result.id)
        assertEquals(1240, result.steamAppId)
        val recorded = recordedRequests.single().url
        assertEquals("/games/lookup/v1", recorded.encodedPath)
        assertEquals("1240", recorded.parameters["appid"])
    }

    @Test
    fun fetchDealsForStore_by_store_maps_to_domain_deals_with_synthesized_id_and_null_cheapshark_fields() = runTest {
        val deals = impl.fetchDealsForStore(SearchParameters(storeID = 61, pageSize = 20))

        assertEquals(1, deals.size)
        val deal = deals.first()
        assertEquals("uuid-1:61", deal.dealID) // "<gameUUID>:<shopId>"
        assertEquals(61, deal.storeID)
        assertEquals("uuid-1", deal.gameID)
        assertEquals("Halo", deal.title)
        assertEquals(9.99, deal.salePriceValue)
        assertEquals("\$9.99", deal.salePriceDenominated)
        assertEquals(19.99, deal.normalPriceValue)
        assertEquals(50.0, deal.savings)
        assertEquals("halo-banner300.png", deal.artwork.thumbnail) // prioritized banner300 over boxart
        assertEquals("https://store/halo", deal.url)
        assertTrue(deal.isLowestEver) // flag "N" survives onto the (Room-cached) store-deal model
        assertTrue(deal.isNewHistoricalLow)
        assertFalse(deal.isStoreLow)
        assertTrue(deal.hasVoucher) // voucher survives onto the store-deal model too
        // ITAD provides none of these.
        assertNull(deal.steamRatingPercent)
        assertNull(deal.metacriticScore)
        assertNull(deal.dealRating)
        assertNull(deal.releaseDate)

        val recorded = recordedRequests.single().url
        assertEquals("/deals/v2", recorded.encodedPath)
        assertEquals(listOf(61), dealsRequestBody().shops)
    }

    @Test
    fun fetchDealsForStore_by_title_resolves_via_search_then_prices() = runTest {
        val deals = impl.fetchDealsForStore(SearchParameters(title = "halo", exact = true))

        assertEquals(1, deals.size)
        val deal = deals.first()
        // Cheapest deal from PRICES_BODY (shop 35, $7.49), carrying the search game's title/boxart.
        assertEquals("uuid-1:35", deal.dealID)
        assertEquals(35, deal.storeID)
        assertEquals("Halo", deal.title)
        assertEquals(7.49, deal.salePriceValue)
        assertEquals("banner400.png", deal.artwork.thumbnail) // prioritized banner400 over boxart
        assertTrue(deal.isLowestEver) // flag "H" derived from the /games/prices/v3 deal entry
        assertFalse(deal.isNewHistoricalLow) // "H" is at the low, but not *new*
        assertFalse(deal.isStoreLow)
        assertFalse(deal.hasVoucher) // no voucher on this entry

        val paths = recordedRequests.map { it.url.encodedPath }
        assertTrue("/games/search/v1" in paths)
        assertTrue("/games/prices/v3" in paths)
    }

    @Test
    fun fetchDealDetails_parses_game_uuid_and_focus_shop_from_dealId() = runTest {
        val details = impl.fetchDealDetails("uuid-1:35")

        assertEquals("uuid-1", details.gameInfo.gameID)
        assertEquals(35, details.gameInfo.storeID) // focus shop parsed from the dealId
        assertEquals("Halo", details.gameInfo.name) // from /games/info/v2
        assertEquals(7.49, details.gameInfo.salePriceValue)
        assertEquals(4.99, details.cheapestPrice?.priceValue) // historyLow.all

        val paths = recordedRequests.map { it.url.encodedPath }
        assertTrue("/games/info/v2" in paths)
        assertTrue("/games/prices/v3" in paths)
    }

    @Test
    fun fetchGames_by_steam_app_id_uses_the_lookup_bridge() = runTest {
        val games = impl.fetchGames(title = "ignored", steamAppID = 1240, limit = 1)

        assertEquals(1, games.size)
        assertEquals("uuid-1", games.first().gameID)
        assertEquals("Halo", games.first().title)
        assertEquals("/games/lookup/v1", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun fetchGames_by_title_uses_search() = runTest {
        val games = impl.fetchGames(title = "halo", steamAppID = null, limit = 5)

        assertEquals(1, games.size)
        assertEquals("uuid-1", games.first().gameID)
        assertEquals("banner400.png", games.first().artwork.thumbnail) // prioritized banner400 over boxart
        assertEquals("/games/search/v1", recordedRequests.single().url.encodedPath)
    }

    @Test
    fun fetchGameDetails_combines_info_and_prices() = runTest {
        val details = impl.fetchGameDetails("uuid-1")

        assertEquals("Halo", details.info.title)
        assertEquals(1240, details.info.steamAppID) // from info `appid`, so the game page can join IGDB by Steam id
        assertEquals(4.99, details.cheapestPriceEver.priceValue)
        assertEquals(1, details.deals.size)
        assertEquals(35, details.deals.first().storeID)
        assertEquals("uuid-1:35", details.deals.first().dealID)
        // Kept so the page can show the deal when the shop list isn't cached.
        assertEquals("GOG", details.deals.first().storeName)
        // The game sheet's letters come from these flags: shop 35's deal is flagged "H".
        assertTrue(details.deals.first().isLowestEver)
        assertFalse(details.deals.first().isNewHistoricalLow)
        assertFalse(details.deals.first().isStoreLow)

        val paths = recordedRequests.map { it.url.encodedPath }
        assertTrue("/games/info/v2" in paths)
        assertTrue("/games/prices/v3" in paths)
    }

    @Test
    fun fetchRegionalPrices_queries_each_country_and_maps_cheapest_deal() = runTest {
        val regions = listOf(Country("US", "United States", "USD"), Country("GB", "United Kingdom", "GBP"))

        val prices = impl.fetchRegionalPrices("uuid-1", regions)

        assertEquals(2, prices.size)
        assertEquals("United States", prices[0].country.name)
        assertEquals(7.49, prices[0].priceValue) // cheapest deal in PRICES_BODY (shop 35)
        assertEquals("\$7.49", prices[0].priceDenominated)
        assertEquals("GB", prices[1].country.code)
        assertEquals(2, recordedRequests.count { it.url.encodedPath == "/games/prices/v3" })
    }

    @Test
    fun fetchGameMeta_maps_catalogue_reviews_stats_and_players_from_info() = runTest {
        val meta = impl.fetchGameMeta("uuid-1")

        assertEquals("uuid-1", meta.gameId)
        assertEquals(1240, meta.steamAppId) // from info `appid`
        assertEquals("2021-12-08", meta.releaseDate)
        assertEquals(listOf("343 Industries"), meta.developers) // companies flattened to names
        assertEquals(listOf("Xbox Game Studios"), meta.publishers)
        assertEquals(listOf("Shooter", "Sci-fi"), meta.tags)
        assertEquals(2, meta.reviews.size)
        assertEquals("steam", meta.reviews.first().source)
        assertEquals(85, meta.reviews.first().score)
        assertEquals(12345, meta.reviews.first().count)
        assertEquals(16763, meta.players?.recent)
        assertEquals(30000, meta.players?.peak)
        assertEquals(5, meta.stats?.rank)
        assertEquals(1000, meta.stats?.waitlisted)
        assertEquals(5000, meta.stats?.collected)
        assertTrue(meta.achievements)
        assertTrue(meta.tradingCards)
        assertFalse(meta.earlyAccess)

        val recorded = recordedRequests.single().url
        assertEquals("/games/info/v2", recorded.encodedPath)
        assertEquals("uuid-1", recorded.parameters["id"])
    }

    @Test
    fun fetchBundlesForGame_maps_the_bundles_containing_the_game() = runTest {
        val bundles = impl.fetchBundlesForGame("uuid-1")

        assertEquals(1, bundles.size)
        assertEquals(16232, bundles.first().id)
        assertEquals("Humble Choice (June 2026)", bundles.first().title)

        val recorded = recordedRequests.single().url
        assertEquals("/games/bundles/v2", recorded.encodedPath)
        assertEquals("uuid-1", recorded.parameters["id"])
        assertEquals("US", recorded.parameters["country"])
    }

    @Test
    fun itadHttpClient_sends_the_api_key_header_to_the_itad_host() = runTest {
        val recorded = mutableListOf<HttpRequestData>()
        val engine = MockEngine { request ->
            recorded += request
            respond(
                content = SHOPS_BODY,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            engine = engine,
        )

        ItadShopsApi(client).getShops().getOrThrow()

        val request = recorded.single()
        assertEquals("test-key", request.headers["ITAD-API-Key"])
        assertEquals(ITAD_HOST, request.url.host)
    }

    @Test
    fun itadHttpClient_retries_on_429_then_succeeds() = runTest {
        var attempts = 0
        val engine = MockEngine { _ ->
            attempts++
            if (attempts == 1) {
                respond(
                    content = "",
                    status = HttpStatusCode.TooManyRequests,
                    headers = headersOf(HttpHeaders.RetryAfter, "0"),
                )
            } else {
                respond(
                    content = SHOPS_BODY,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "application/json"),
                )
            }
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            engine = engine,
        )

        val shops = ItadShopsApi(client).getShops().getOrThrow()

        assertEquals(2, attempts) // initial 429 + one retry that succeeded
        assertTrue(shops.isNotEmpty())
    }

    @Test
    fun itadHttpClient_gives_up_after_max_retries_on_persistent_429() = runTest {
        var attempts = 0
        val engine = MockEngine { _ ->
            attempts++
            respond(
                content = "",
                status = HttpStatusCode.TooManyRequests,
                headers = headersOf(HttpHeaders.RetryAfter, "0"),
            )
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            engine = engine,
        )

        assertFailsWith<Throwable> { ItadShopsApi(client).getShops().getOrThrow() }

        // 1 initial attempt + 3 retries (ITAD_MAX_RETRIES)
        assertEquals(4, attempts)
    }

    @Test
    fun itadHttpClient_fails_at_once_when_retry_after_exceeds_what_the_timeout_allows() = runTest {
        var attempts = 0
        val engine = MockEngine { _ ->
            attempts++
            respond(content = "", status = HttpStatusCode.TooManyRequests, headers = headersOf(HttpHeaders.RetryAfter, "138"))
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            engine = engine,
        )

        val start = TimeSource.Monotonic.markNow()
        assertFailsWith<Throwable> { ItadShopsApi(client).getShops().getOrThrow() }
        val elapsed = start.elapsedNow()

        assertEquals(1, attempts) // no retry: waiting 138 s would outlast the request timeout anyway
        assertTrue(elapsed < 5.seconds, "should not wait out Retry-After, took $elapsed")
    }

    @Test
    fun itadHttpClient_still_retries_a_retry_after_within_the_limit() = runTest {
        var attempts = 0
        val engine = MockEngine { _ ->
            attempts++
            if (attempts == 1) {
                respond(content = "", status = HttpStatusCode.TooManyRequests, headers = headersOf(HttpHeaders.RetryAfter, "$ITAD_MAX_RETRY_AFTER_SECONDS"))
            } else {
                respond(content = SHOPS_BODY, status = HttpStatusCode.OK, headers = headersOf(HttpHeaders.ContentType, "application/json"))
            }
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            engine = engine,
        )

        ItadShopsApi(client).getShops().getOrThrow()

        assertEquals(2, attempts)
    }

    @Test
    fun itadHttpClient_caps_simultaneous_in_flight_requests() = runTest {
        // MockEngine runs the handler on the engine's own (multi-threaded) dispatcher, not runTest's
        // scheduler, so these counters are touched from several threads at once — guard every
        // read-modify-write. Unsynchronized `inFlight++` lets two threads both read 0 and write 1,
        // which silently caps maxInFlight at 1 and fails the assertion on a busy CI machine.
        val counters = Mutex()
        var inFlight = 0
        var maxInFlight = 0
        var handled = 0
        // Completed once two requests sit inside the handler together. Holding the first request
        // until a second joins reaches the overlap by rendezvous rather than by out-waiting a fixed
        // delay, which is what made this timing-dependent across machines.
        val bothInFlight = CompletableDeferred<Unit>()
        val engine = MockEngine { _ ->
            counters.withLock {
                inFlight++
                maxInFlight = maxOf(maxInFlight, inFlight)
                if (inFlight == 2) bothInFlight.complete(Unit)
            }
            // Bounded wait: if the limiter wrongly serialized the calls nobody ever joins, and the
            // timeout lets the test fail on maxInFlight below instead of hanging until runTest dies.
            // Kept short — every one of the five requests pays it in that failure case.
            withTimeoutOrNull(2.seconds) { bothInFlight.await() }
            counters.withLock {
                inFlight--
                handled++
            }
            respond(
                content = SHOPS_BODY,
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        val client = itadHttpClient(
            json = Json { ignoreUnknownKeys = true },
            buildUtil = RemoteBuildUtil { RemoteBuildType.RELEASE },
            apiKey = "test-key",
            maxConcurrency = 2,
            engine = engine,
        )

        // Fire five requests at once; the limiter must keep no more than two in flight.
        coroutineScope {
            repeat(5) { launch { ItadShopsApi(client).getShops().getOrThrow() } }
        }

        assertEquals(5, handled) // all five still complete, just throttled
        assertEquals(2, maxInFlight) // never more than the permit count, and the cap is actually reached
    }

    private companion object {
        // language=JSON
        private const val SHOPS_BODY = """[ { "id": 61, "title": "Steam" } ]"""

        // language=JSON — the live /deals/v2 envelope: { nextOffset, hasMore, list:[ game{ assets, deal } ] }.
        private const val DEALS_BODY = """{
            "nextOffset": 1,
            "hasMore": false,
            "list": [
              {
                "id": "uuid-1",
                "slug": "halo",
                "title": "Halo",
                "assets": { "boxart": "halo-box.png", "banner300": "halo-banner300.png" },
                "deal": {
                  "shop": { "id": 61, "name": "Steam" },
                  "price": { "amount": 9.99, "amountInt": 999, "currency": "USD" },
                  "regular": { "amount": 19.99, "amountInt": 1999, "currency": "USD" },
                  "cut": 50,
                  "flag": "N",
                  "voucher": "SUMMER10",
                  "url": "https://store/halo"
                }
              }
            ]
          }"""

        // language=JSON — /games/info/v2 returns the rich game-info object (header + catalogue + live signals).
        private const val INFO_BODY = """{
            "id": "uuid-1",
            "slug": "halo",
            "title": "Halo",
            "type": "game",
            "mature": false,
            "assets": { "boxart": "info-box.png", "banner400": "info-banner400.png" },
            "appid": 1240,
            "earlyAccess": false,
            "achievements": true,
            "tradingCards": true,
            "releaseDate": "2021-12-08",
            "tags": [ "Shooter", "Sci-fi" ],
            "developers": [ { "id": 1, "name": "343 Industries" } ],
            "publishers": [ { "id": 2, "name": "Xbox Game Studios" } ],
            "reviews": [
              { "score": 85, "source": "steam", "count": 12345, "url": "https://steam/reviews" },
              { "score": 87, "source": "Metacritic", "count": 42, "url": "https://mc/halo" }
            ],
            "stats": { "rank": 5, "waitlisted": 1000, "collected": 5000 },
            "players": { "recent": 16763, "day": 16967, "week": 20000, "peak": 30000 }
          }"""

        // language=JSON
        private const val PRICES_BODY = """[
            {
              "id": "uuid-1",
              "historyLow": { "all": { "amount": 4.99, "amountInt": 499, "currency": "USD" } },
              "deals": [
                {
                  "shop": { "id": 35, "name": "GOG" },
                  "price": { "amount": 7.49, "amountInt": 749, "currency": "USD" },
                  "regular": { "amount": 19.99, "amountInt": 1999, "currency": "USD" },
                  "cut": 63,
                  "flag": "H",
                  "url": "https://gog/halo"
                }
              ]
            }
          ]"""

        // language=JSON
        private const val HISTORY_BODY = """[
            {
              "timestamp": "2026-01-01T00:00:00Z",
              "shop": { "id": 61, "name": "Steam" },
              "deal": { "price": { "amount": 5.99, "amountInt": 599, "currency": "USD" }, "regular": { "amount": 19.99, "amountInt": 1999, "currency": "USD" }, "cut": 70 }
            },
            {
              "timestamp": "2026-02-01T00:00:00Z",
              "shop": { "id": 61, "name": "Steam" },
              "deal": null
            }
          ]"""

        // language=JSON — a game-typed entry plus a null-typed (software, as ITAD reports it) and an
        // unknown-typed entry that the allow-list must drop. uuid-1 stays first so order assertions hold.
        private const val SEARCH_BODY =
            """[
              { "id": "uuid-1", "slug": "halo", "title": "Halo", "type": "game", "assets": { "boxart": "box.png", "banner400": "banner400.png" } },
              { "id": "uuid-sw", "slug": "photo-editor", "title": "Photo Editor", "assets": { "boxart": "ps.png" } },
              { "id": "uuid-hw", "slug": "gamepad", "title": "Gamepad", "type": "hardware", "assets": { "boxart": "gp.png" } }
            ]"""

        // language=JSON
        private const val LOOKUP_BODY = """{ "found": true, "game": { "id": "uuid-1", "slug": "halo", "title": "Halo" } }"""

        // A bare array of bundles (the live /bundles/v1 shape), one bundle with two tiers.
        // language=JSON
        private const val BUNDLES_BODY = """[
          {
            "id": 16232,
            "title": "Humble Choice (June 2026)",
            "page": { "id": 1, "name": "Humble Bundle", "shopId": 37 },
            "url": "https://humble.example/c/123",
            "details": "https://isthereanydeal.com/bundles/16232",
            "isMature": false,
            "publish": "2026-06-02T20:57:58+02:00",
            "expiry": "2026-07-07T19:00:00+02:00",
            "counts": { "games": 8, "media": 1 },
            "tiers": [
              {
                "price": { "amount": 14.99, "amountInt": 1499, "currency": "USD" },
                "addon": false,
                "games": [ { "id": "g1", "slug": "construction-simulator", "title": "Construction Simulator", "type": "game", "assets": { "boxart": "cs-box.png" } } ]
              },
              {
                "price": { "amount": 24.99, "amountInt": 2499, "currency": "USD" },
                "addon": true,
                "games": [ { "id": "g2", "slug": "another-game", "title": "Another Game", "type": "game", "assets": { "boxart": "ag-box.png" } } ]
              }
            ]
          }
        ]"""

        // Two bundles: 100 has a real game tier; 101 has only software → must be dropped by fetchBundles.
        // language=JSON
        private const val MIXED_BUNDLES_BODY = """[
          {
            "id": 100,
            "title": "Game Bundle",
            "url": "https://b/100",
            "tiers": [
              { "price": { "amount": 9.99, "amountInt": 999, "currency": "USD" }, "addon": false,
                "games": [ { "id": "g1", "title": "Real Game", "type": "game", "assets": { "boxart": "g1.png" } } ] }
            ]
          },
          {
            "id": 101,
            "title": "Software Bundle",
            "url": "https://b/101",
            "tiers": [
              { "price": { "amount": 4.99, "amountInt": 499, "currency": "USD" }, "addon": false,
                "games": [ { "id": "s1", "title": "Photo Editor", "assets": { "boxart": "s1.png" } } ] }
            ]
          }
        ]"""
    }
}
