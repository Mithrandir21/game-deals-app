package pm.bam.gamedeals.remote.itad.mappers

import pm.bam.gamedeals.remote.itad.models.RemoteItadIdRef
import pm.bam.gamedeals.remote.itad.models.ItadMoney
import pm.bam.gamedeals.remote.itad.models.ItadGamePrices
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.CopyPlatforms
import kotlinx.collections.immutable.persistentListOf
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.remote.itad.models.RemoteItadBundle
import pm.bam.gamedeals.remote.itad.models.RemoteItadBundleTier
import pm.bam.gamedeals.remote.itad.models.RemoteItadDealEntry
import pm.bam.gamedeals.remote.itad.models.RemoteItadGameAssets
import pm.bam.gamedeals.remote.itad.models.RemoteItadPrice
import pm.bam.gamedeals.remote.itad.models.RemoteItadSearchGame
import pm.bam.gamedeals.remote.itad.models.RemoteItadShopRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ItadMappersTest {

    @Test
    fun isHistoryLowFlag_true_only_for_new_or_at_historical_low() {
        assertTrue("N".isHistoryLowFlag()) // price just hit a new historical low
        assertTrue("H".isHistoryLowFlag()) // currently at the historical low
    }

    @Test
    fun isHistoryLowFlag_false_for_other_or_missing_flags() {
        assertFalse("S".isHistoryLowFlag()) // other ITAD marker
        assertFalse(null.isHistoryLowFlag()) // no flag
        assertFalse("".isHistoryLowFlag())
        assertFalse("n".isHistoryLowFlag()) // case-sensitive; ITAD emits uppercase
    }

    @Test
    fun isNewHistoryLowFlag_true_only_for_new_low() {
        assertTrue("N".isNewHistoryLowFlag())
        assertFalse("H".isNewHistoryLowFlag()) // at the low, but not *new*
        assertFalse("S".isNewHistoryLowFlag())
        assertFalse(null.isNewHistoryLowFlag())
        assertFalse("n".isNewHistoryLowFlag()) // case-sensitive
    }

    @Test
    fun isStoreLowFlag_true_only_for_store_low() {
        assertTrue("S".isStoreLowFlag())
        assertFalse("N".isStoreLowFlag())
        assertFalse("H".isStoreLowFlag())
        assertFalse(null.isStoreLowFlag())
        assertFalse("s".isStoreLowFlag()) // case-sensitive
    }

    @Test
    fun isVoucherPresent_true_only_for_non_blank_code() {
        assertTrue("SUMMER10".isVoucherPresent())
        assertFalse(null.isVoucherPresent())
        assertFalse("".isVoucherPresent())
        assertFalse("   ".isVoucherPresent()) // blank-only is treated as absent
    }

    @Test
    fun toItadDeal_maps_flag_and_voucher_to_discrete_badge_signals() {
        // flag "N" + a voucher → new historical low (which is also a historical low) + voucher present.
        dealEntry(flag = "N", voucher = "SUMMER10").toItadDeal(gameId = "uuid", gameTitle = "Game").let {
            assertTrue(it.isLowestEver)
            assertTrue(it.isNewHistoricalLow)
            assertFalse(it.isStoreLow)
            assertTrue(it.hasVoucher)
        }
        // flag "H" → at the historical low, but not new, and no voucher.
        dealEntry(flag = "H", voucher = null).toItadDeal(gameId = "uuid", gameTitle = "Game").let {
            assertTrue(it.isLowestEver)
            assertFalse(it.isNewHistoricalLow)
            assertFalse(it.isStoreLow)
            assertFalse(it.hasVoucher)
        }
        // flag "S" → store low only (not a historical low).
        dealEntry(flag = "S", voucher = null).toItadDeal(gameId = "uuid", gameTitle = "Game").let {
            assertFalse(it.isLowestEver)
            assertFalse(it.isNewHistoricalLow)
            assertTrue(it.isStoreLow)
            assertFalse(it.hasVoucher)
        }
        // No flag, no voucher → no badge signals.
        dealEntry(flag = null, voucher = null).toItadDeal(gameId = "uuid", gameTitle = "Game").let {
            assertFalse(it.isLowestEver)
            assertFalse(it.isNewHistoricalLow)
            assertFalse(it.isStoreLow)
            assertFalse(it.hasVoucher)
        }
    }

    @Test
    fun isGameLikeProductType_true_only_for_game_dlc_or_package() {
        assertTrue("game".isGameLikeProductType())
        assertTrue("dlc".isGameLikeProductType())
        assertTrue("package".isGameLikeProductType())
        assertTrue("Game".isGameLikeProductType()) // case-insensitive
        assertTrue("PACKAGE".isGameLikeProductType())
    }

    @Test
    fun isGameLikeProductType_false_for_non_games_and_null_types() {
        // ITAD leaves software/hardware (and soundtracks/drivers) with a null type — all dropped.
        assertFalse(null.isGameLikeProductType()) // fail-closed: software reports null here
        assertFalse("".isGameLikeProductType())
        assertFalse("software".isGameLikeProductType())
        assertFalse("hardware".isGameLikeProductType())
        assertFalse("mod".isGameLikeProductType()) // unrecognised type dropped
    }

    @Test
    fun toBundle_keeps_only_game_like_tier_games() {
        val bundle = RemoteItadBundle(
            id = 1,
            title = "Mixed Bundle",
            url = "https://b/1",
            tiers = listOf(
                bundleTier(
                    searchGame("g1", "Real Game", type = "game"),
                    searchGame("p1", "Game Pack", type = "package"),
                    searchGame("sw", "Photo Editor", type = null), // software → null type
                    searchGame("hw", "Controller", type = "hardware"),
                ),
            ),
        ).toBundle()

        assertEquals(listOf("g1", "p1"), bundle.games.map { it.id }) // union keeps only game-like
        assertEquals(listOf("g1", "p1"), bundle.tiers.single().games.map { it.id }) // tier list too
    }

    @Test
    fun toBundle_yields_no_games_for_a_software_only_bundle() {
        val bundle = RemoteItadBundle(
            id = 2,
            title = "Software Bundle",
            url = "https://b/2",
            tiers = listOf(bundleTier(searchGame("sw", "Photo Editor", type = null))), // null-typed software
        ).toBundle()

        assertTrue(bundle.games.isEmpty()) // fetchBundles then drops the now-empty bundle
    }

    @Test
    fun toBundle_keeps_the_cheapest_tier_currency() {
        val game = searchGame("g1", "Real Game", type = "game")
        val bundle = RemoteItadBundle(
            id = 3,
            title = "Tiered Bundle",
            url = "https://b/3",
            tiers = listOf(
                RemoteItadBundleTier(price = RemoteItadPrice(amount = 12.0, currency = "USD"), games = listOf(game)),
                RemoteItadBundleTier(price = RemoteItadPrice(amount = 1.0, currency = "USD"), games = listOf(game)),
            ),
        ).toBundle()

        assertEquals(1.0, bundle.priceValue)
        assertEquals("USD", bundle.currency)
    }

    @Test
    fun a_game_that_is_always_free_is_not_marked_at_its_all_time_low() {
        // ITAD flags a permanently free game "H"; with no price and no discount there is no deal to mark.
        freeEntry(flag = "H", cut = 0).toItadDeal(gameId = "uuid", gameTitle = "Game").let { assertFalse(it.isLowestEver) }
        // A game that has just gone free for good (a new low) or is free for a while (a 100% cut) keeps its letter.
        freeEntry(flag = "N", cut = 0).toItadDeal(gameId = "uuid", gameTitle = "Game").let {
            assertTrue(it.isLowestEver)
            assertTrue(it.isNewHistoricalLow)
        }
        freeEntry(flag = "H", cut = 100).toItadDeal(gameId = "uuid", gameTitle = "Game").let { assertTrue(it.isLowestEver) }
        // A full-price game that has never been cheaper keeps its H.
        dealEntry(flag = "H", voucher = null).copy(cut = 0).toItadDeal(gameId = "uuid", gameTitle = "Game").let { assertTrue(it.isLowestEver) }
    }

    @Test
    fun toItadDeal_keeps_the_sale_end_time_and_ignores_a_missing_or_unreadable_one() {
        val ends = dealEntry(flag = null, voucher = null).copy(expiry = "2026-12-20T18:00:00+01:00")
        assertEquals(1_797_786_000_000, ends.toItadDeal(gameId = "uuid", gameTitle = "Game").expiryEpochMs)
        assertNull(dealEntry(flag = null, voucher = null).toItadDeal(gameId = "uuid", gameTitle = "Game").expiryEpochMs)
        assertNull(dealEntry(flag = null, voucher = null).copy(expiry = "soon").toItadDeal(gameId = "uuid", gameTitle = "Game").expiryEpochMs)
    }

    // Shapes from the live replies checked on 24 Dec 2026.
    @Test
    fun toItadDeal_keeps_the_systems_a_store_lists_and_whether_the_copy_is_for_steam() {
        fun platforms(fields: String, shop: Int = 35): CopyPlatforms = Json { ignoreUnknownKeys = true }
            .decodeFromString<RemoteItadDealEntry>("""{"shop":{"id":$shop,"name":"S"},"price":{"amount":1.0},"url":"u"$fields}""")
            .toItadDeal(gameId = "uuid", gameTitle = "Game").platforms

        assertEquals(CopyPlatforms.of(mac = true, linux = true), platforms(""","drm":[{"id":1000,"name":"DRM Free"}],"platforms":[{"id":1,"name":"Windows"},{"id":2,"name":"Mac"},{"id":3,"name":"Linux"}]"""))
        assertEquals(CopyPlatforms.of(steam = true), platforms(""","drm":[{"id":61,"name":"Steam"}],"platforms":[{"id":1,"name":"Windows"}]"""))
        assertEquals(CopyPlatforms.of(steam = true), platforms("", shop = 61), "Steam's own copy")
        assertEquals(CopyPlatforms.Unknown, platforms(""","drm":[],"platforms":[]"""), "Epic lists nothing")
        assertEquals(CopyPlatforms.Unknown, platforms(""","drm":null,"platforms":null"""))
    }

    @Test
    fun the_systems_reach_every_model_a_row_is_built_from() {
        val deal = dealEntry(flag = null, voucher = null).copy(platforms = listOf(RemoteItadIdRef(2))).toItadDeal(gameId = "uuid", gameTitle = "Game")
        val expected = CopyPlatforms.of(mac = true, steam = true)
        val prices = ItadGamePrices("uuid", historyLowAll = null, deals = persistentListOf(deal, deal.copy(price = ItadMoney(99.0, "USD"), platforms = CopyPlatforms.Unknown)))

        assertEquals(expected, deal.toDeal().platforms)
        assertEquals(expected, prices.toBundleGamePrice().bestPlatforms, "the cheapest copy's, not another store's")
        assertEquals(listOf(expected, CopyPlatforms.Unknown), prices.toGameDetails(title = "Game", artwork = GameArtwork(), steamAppId = null).deals.map { it.platforms })
    }

    private fun freeEntry(flag: String?, cut: Int): RemoteItadDealEntry =
        dealEntry(flag = flag, voucher = null).copy(price = RemoteItadPrice(amount = 0.0, currency = "USD"), cut = cut)

    private fun dealEntry(flag: String?, voucher: String?): RemoteItadDealEntry =
        RemoteItadDealEntry(
            shop = RemoteItadShopRef(id = 61, name = "Steam"),
            price = RemoteItadPrice(amount = 9.99, currency = "USD"),
            regular = RemoteItadPrice(amount = 19.99, currency = "USD"),
            cut = 50,
            url = "https://store/game",
            flag = flag,
            voucher = voucher,
        )

    private fun searchGame(id: String, title: String, type: String?): RemoteItadSearchGame =
        RemoteItadSearchGame(id = id, title = title, type = type, assets = RemoteItadGameAssets(boxart = "$id.png"))

    private fun bundleTier(vararg games: RemoteItadSearchGame): RemoteItadBundleTier =
        RemoteItadBundleTier(price = RemoteItadPrice(amount = 9.99, currency = "USD"), games = games.toList())
}
