package pm.bam.gamedeals.domain.repositories.franchise

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.models.BundleGamePrice
import pm.bam.gamedeals.domain.models.FollowedFranchise
import pm.bam.gamedeals.domain.models.FranchiseSaleGame
import pm.bam.gamedeals.domain.models.IgdbGame
import pm.bam.gamedeals.domain.repositories.games.GamesRepository
import pm.bam.gamedeals.domain.repositories.igdb.IgdbRepository
import pm.bam.gamedeals.domain.repositories.notifications.deliverAll
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FollowedFranchiseCheckerTest {

    private val followedRepository: FollowedFranchiseRepository = mock(MockMode.autoUnit)
    private val igdbRepository: IgdbRepository = mock(MockMode.autoUnit)
    private val gamesRepository: GamesRepository = mock(MockMode.autoUnit)
    private val regionRepository: RegionRepository = mock(MockMode.autoUnit) {
        everySuspend { getSelectedCountryCode() } returns "US"
    }
    private val seenStore: FollowedDealSeenStore = mock(MockMode.autoUnit) {
        everySuspend { country() } returns "US"
    }
    private val snapshotStore: FranchiseSaleSnapshotStore = mock(MockMode.autoUnit)
    private val checker = FollowedFranchiseCheckerImpl(followedRepository, igdbRepository, gamesRepository, regionRepository, seenStore, snapshotStore) { game, franchise, cut, price ->
        "$game|$franchise|$cut|$price"
    }

    private fun franchise(id: Long, name: String) = FollowedFranchise(franchiseId = id, name = name, addedAtMs = 0L)

    private fun igdbGame(id: Long, name: String, steamAppId: Int?) =
        IgdbGame(id = id, name = name, summary = null, steamAppId = steamAppId)

    private fun price(id: String, best: Double?, cut: Int?) = BundleGamePrice(
        gameId = id,
        bestShopName = null,
        bestPriceValue = best,
        bestPriceDenominated = best?.let { "$$it" },
        bestCutPercent = cut,
        historicalLowValue = null,
        historicalLowDenominated = null,
    )

    @Test
    fun no_followed_franchises_skips_all_lookups_and_returns_empty() = runTest {
        everySuspend { followedRepository.getFollowed() } returns emptyList()
        everySuspend { seenStore.get() } returns emptySet()

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())

        verifySuspend(exactly(0)) { igdbRepository.fetchFranchiseGames(any(), any()) }
        verifySuspend(exactly(0)) { gamesRepository.getGamePrices(any()) }
    }

    @Test
    fun collect_persists_the_full_on_sale_snapshot() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns emptySet()
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))

        checker.collectCrossedAlerts().deliverAll()

        // The full current on-sale set is persisted (regardless of which are *new*) for the in-app screen.
        verifySuspend(exactly(1)) {
            snapshotStore.replace(
                listOf(
                    FranchiseSaleGame(
                        franchiseId = 1L, franchiseName = "Halo", igdbGameId = 10L, itadGameId = "itad-10",
                        title = "Halo 5", cutPercent = 75, priceValue = 7.49, priceDenominated = "\$7.49", country = "US",
                    ),
                )
            )
        }
    }

    @Test
    fun seedSeen_merges_a_new_follows_on_sale_signatures_into_the_seen_set() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))
        everySuspend { seenStore.get() } returns setOf("other@1.0")

        checker.seedSeen(1L)

        // The franchise's currently-on-sale signature is baselined so the next poll won't tray-alert it,
        // while other franchises' already-seen signatures survive.
        verifySuspend(exactly(1)) { seenStore.replace(setOf("other@1.0", "itad-10@7.49"), "US") }
    }

    @Test
    fun an_on_sale_game_emits_an_alert_carrying_the_itad_game_id_and_is_remembered() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns emptySet()
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))

        val alerts = checker.collectCrossedAlerts().deliverAll()

        assertEquals(1, alerts.size)
        assertEquals("itad-10", alerts.first().gameId)
        assertEquals("Halo 5|Halo|75|\$7.49", alerts.first().title)
        verifySuspend(exactly(1)) { seenStore.replace(setOf("itad-10@7.49"), "US") }
    }

    @Test
    fun an_already_seen_deal_at_the_same_price_is_suppressed() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns setOf("itad-10@7.49")
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())
        // Still pruned to the current on-sale set, so an ended-then-returned deal re-alerts later.
        verifySuspend(exactly(1)) { seenStore.replace(setOf("itad-10@7.49"), "US") }
    }

    @Test
    fun a_deeper_discount_re_alerts() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns setOf("itad-10@7.49")
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 5.0, cut = 80))

        val alerts = checker.collectCrossedAlerts().deliverAll()

        assertEquals(1, alerts.size)
        assertEquals("itad-10", alerts.first().gameId)
    }

    @Test
    fun a_game_with_no_current_deal_is_skipped() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns emptySet()
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = null, cut = null))

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())
        verifySuspend(exactly(1)) { seenStore.replace(emptySet(), "US") }
    }

    @Test
    fun a_game_without_a_steam_id_never_reaches_the_itad_lookup() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = null))
        everySuspend { seenStore.get() } returns emptySet()

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())

        verifySuspend(exactly(0)) { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) }
        verifySuspend(exactly(0)) { gamesRepository.getGamePrices(any()) }
    }

    @Test
    fun a_game_itad_does_not_track_is_dropped_before_pricing() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns null
        everySuspend { seenStore.get() } returns emptySet()

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())

        verifySuspend(exactly(0)) { gamesRepository.getGamePrices(any()) }
    }

    @Test
    fun a_franchise_whose_igdb_fetch_fails_contributes_nothing() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } throws RuntimeException("igdb down")
        everySuspend { seenStore.get() } returns emptySet()

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())
    }

    @Test
    fun the_first_poll_after_a_country_switch_takes_note_without_alerting() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        // Seen in the US at $7.49; the same deal now prices at ¥750 in Japan.
        everySuspend { seenStore.get() } returns setOf("itad-10@7.49")
        everySuspend { seenStore.country() } returns "US"
        everySuspend { regionRepository.getSelectedCountryCode() } returns "JP"
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 750.0, cut = 75))

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())
        verifySuspend(exactly(1)) { seenStore.replace(setOf("itad-10@750.0"), "JP") }
    }

    @Test
    fun a_seen_set_without_a_country_still_alerts_on_new_deals() = runTest {
        // Sets saved before the country was recorded compare as before, rather than swallowing a real alert.
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { seenStore.get() } returns emptySet()
        everySuspend { seenStore.country() } returns null
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))

        assertEquals(1, checker.collectCrossedAlerts().deliverAll().size)
    }

    @Test
    fun seedSeen_keeps_the_stored_country_so_a_pending_switch_is_not_lost() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(any(), any()) } returns "itad-10"
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 750.0, cut = 75))
        everySuspend { seenStore.get() } returns setOf("other@1.0")
        everySuspend { seenStore.country() } returns "US"
        everySuspend { regionRepository.getSelectedCountryCode() } returns "JP"

        checker.seedSeen(1L)

        verifySuspend(exactly(1)) { seenStore.replace(setOf("other@1.0", "itad-10@750.0"), "US") }
    }

    private fun sale(franchiseId: Long, itadId: String, price: Double) = FranchiseSaleGame(
        franchiseId = franchiseId, franchiseName = "F$franchiseId", igdbGameId = franchiseId * 10, itadGameId = itadId,
        title = itadId, cutPercent = 50, priceValue = price, priceDenominated = "\$$price", country = "US",
    )

    private fun halo_ok_and_zelda_failing() {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"), franchise(2L, "Zelda"))
        everySuspend { igdbRepository.fetchFranchiseGames(1L, any()) } returns listOf(igdbGame(10L, "Halo 5", steamAppId = 500))
        everySuspend { igdbRepository.fetchFranchiseGames(2L, any()) } throws RuntimeException("igdb down")
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(500, any()) } returns "itad-10"
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))
    }

    @Test
    fun a_failed_franchise_keeps_its_seen_deals_and_last_snapshot() = runTest {
        halo_ok_and_zelda_failing()
        // Zelda's deal was seen last poll; its lookup failing now says nothing about whether the sale ended.
        everySuspend { seenStore.get() } returns setOf("itad-10@7.49", "itad-20@5.0")
        everySuspend { snapshotStore.get() } returns listOf(sale(1L, "itad-10", 7.49), sale(2L, "itad-20", 5.0))

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())

        verifySuspend(exactly(1)) { seenStore.replace(setOf("itad-10@7.49", "itad-20@5.0"), "US") }
        verifySuspend(exactly(1)) {
            snapshotStore.replace(
                listOf(
                    FranchiseSaleGame(
                        franchiseId = 1L, franchiseName = "Halo", igdbGameId = 10L, itadGameId = "itad-10",
                        title = "Halo 5", cutPercent = 75, priceValue = 7.49, priceDenominated = "\$7.49", country = "US",
                    ),
                    sale(2L, "itad-20", 5.0),
                ),
            )
        }
    }

    @Test
    fun a_failed_game_lookup_leaves_the_seen_set_unpruned() = runTest {
        everySuspend { followedRepository.getFollowed() } returns listOf(franchise(1L, "Halo"))
        everySuspend { igdbRepository.fetchFranchiseGames(any(), any()) } returns
            listOf(igdbGame(10L, "Halo 5", steamAppId = 500), igdbGame(11L, "Halo 4", steamAppId = 400))
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(500, any()) } returns "itad-10"
        everySuspend { gamesRepository.lookUpGameIdBySteamAppId(400, any()) } throws RuntimeException("itad down")
        everySuspend { gamesRepository.getGamePrices(any()) } returns listOf(price("itad-10", best = 7.49, cut = 75))
        everySuspend { seenStore.get() } returns setOf("itad-11@4.0")
        everySuspend { snapshotStore.get() } returns emptyList()

        // Halo 5's deal is new and still alerts; Halo 4's lookup failed, so its remembered deal stays remembered.
        assertEquals(1, checker.collectCrossedAlerts().deliverAll().size)
        verifySuspend(exactly(1)) { seenStore.replace(setOf("itad-11@4.0", "itad-10@7.49"), "US") }
    }

    @Test
    fun a_country_switch_poll_with_a_failed_franchise_leaves_the_note_for_later() = runTest {
        halo_ok_and_zelda_failing()
        everySuspend { seenStore.get() } returns setOf("itad-20@5.0")
        everySuspend { seenStore.country() } returns "JP"
        everySuspend { snapshotStore.get() } returns emptyList()

        assertTrue(checker.collectCrossedAlerts().deliverAll().isEmpty())
        // Recording only Halo under the new country would make Zelda's unchanged deals alert once it loads.
        verifySuspend(exactly(0)) { seenStore.replace(any(), any()) }
    }
}
