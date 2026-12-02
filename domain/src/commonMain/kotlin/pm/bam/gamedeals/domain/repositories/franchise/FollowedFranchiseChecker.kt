package pm.bam.gamedeals.domain.repositories.franchise

import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlin.coroutines.cancellation.CancellationException
import pm.bam.gamedeals.domain.models.FollowedFranchise
import pm.bam.gamedeals.domain.models.FranchiseSaleGame
import pm.bam.gamedeals.domain.models.IgdbGame
import pm.bam.gamedeals.domain.repositories.games.GamesRepository
import pm.bam.gamedeals.domain.repositories.igdb.IgdbRepository
import pm.bam.gamedeals.domain.repositories.notifications.CollectedAlerts
import pm.bam.gamedeals.domain.repositories.notifications.PendingNotificationAlert
import pm.bam.gamedeals.domain.repositories.region.RegionRepository

/**
 * The client-side half of followed-franchise notifications: for each franchise the user follows, fetch its
 * games, resolve them to the user's region prices through the existing IGDB→ITAD Steam-appid bridge, and
 * compute which are on sale. Driven by the same background poll as the ITAD notification sync, so it inherits
 * the user's opt-in + schedule.
 *
 * Reuses the same recipe as tag discovery's `trackedResults`: drop games without a Steam app id, resolve the
 * rest to ITAD ids concurrently (30-day cached lookups), then a single batched price query. Unlike the ITAD
 * waitlist path this is **not** login-gated — following works logged-out, so these alerts do too.
 *
 * Two consumers of the same on-sale computation:
 *  - [collectCrossedAlerts] emits a [PendingNotificationAlert] only for *newly* on-sale games (deduped via
 *    [FollowedDealSeenStore], signature = `gameId@price`), and persists the **full** on-sale set to
 *    [FranchiseSaleSnapshotStore] so the in-app Followed-series screen can surface current sales.
 *  - [currentOnSale] returns the full current set on demand (the screen's pull-to-refresh).
 *
 * Best-effort throughout — a failed franchise (IGDB/ITAD error) contributes nothing rather than failing. A failure is
 * not "the sale ended", though: while any franchise failed, the poll keeps that franchise's last snapshot and
 * prunes nothing from the seen set, so its unchanged deals don't alert again once the lookup recovers.
 */
interface FollowedFranchiseChecker {
    /** Newly on-sale games as alerts; they're remembered as seen only when [CollectedAlerts.acknowledge] says posted. */
    suspend fun collectCrossedAlerts(): CollectedAlerts

    /** The full set of games currently on sale across followed franchises (no persistence/dedup). */
    suspend fun currentOnSale(): List<FranchiseSaleGame>
}

internal class FollowedFranchiseCheckerImpl(
    private val followedFranchiseRepository: FollowedFranchiseRepository,
    private val igdbRepository: IgdbRepository,
    private val gamesRepository: GamesRepository,
    private val regionRepository: RegionRepository,
    private val seenStore: FollowedDealSeenStore,
    private val snapshotStore: FranchiseSaleSnapshotStore,
    private val franchiseAlertTitle: (gameTitle: String, franchiseName: String, cutPercent: Int, priceDenominated: String) -> String,
) : FollowedFranchiseChecker, FranchiseFollowSeeder {

    override suspend fun collectCrossedAlerts(): CollectedAlerts {
        val country = regionRepository.getSelectedCountryCode()
        val scan = onSaleIn(country)
        val onSale = scan.games
        // Persist the full snapshot every poll (regardless of deltas) so the Followed-series screen always
        // has fresh "current sales" to render. A franchise that failed keeps what it last showed. Best-effort — a
        // write failure must not fail the poll.
        runCatching { snapshotStore.replace(onSale + keptFromLastSnapshot(scan, country)) }

        val seen = seenStore.get()
        val seenCountry = seenStore.country()
        val currentSignatures = onSale.map { it.signature }.toSet()
        val new = onSale.filter { it.signature !in seen }.distinctBy { it.signature }

        // Signatures carry the price, which is in the country's currency. After a country switch every one
        // of them is new although no deal changed, so the first poll there only takes note of what's on sale. With
        // a franchise missing from that note, a later poll takes it again rather than alert that franchise's deals.
        if (seenCountry != null && seenCountry != country) {
            return CollectedAlerts(emptyList()) { if (scan.failed.isEmpty()) seenStore.replace(currentSignatures, country) }
        }

        val alerts = new.map { game ->
            PendingNotificationAlert(
                notificationId = "$FOLLOWED_DEAL_ID_PREFIX${game.signature}",
                title = franchiseAlertTitle(game.title, game.franchiseName, game.cutPercent, game.priceDenominated),
                games = emptyList(),
                gameId = game.itadGameId,
            )
        }
        // Prune the remembered set to what's on sale right now, so an ended-then-returned deal re-alerts. A franchise
        // that failed can't say what ended, and signatures don't record their franchise, so that poll prunes nothing.
        // A deal the phone didn't post stays unseen, so the next poll alerts it again.
        return CollectedAlerts(alerts) { delivered ->
            val notPosted = (alerts - delivered.toSet()).map { it.notificationId.removePrefix(FOLLOWED_DEAL_ID_PREFIX) }.toSet()
            val remembered = if (scan.failed.isEmpty()) currentSignatures else seen + currentSignatures
            seenStore.replace(remembered - notPosted, country)
        }
    }

    override suspend fun currentOnSale(): List<FranchiseSaleGame> = onSaleIn(regionRepository.getSelectedCountryCode()).games

    private suspend fun keptFromLastSnapshot(scan: OnSaleScan, country: String): List<FranchiseSaleGame> {
        if (scan.failed.isEmpty()) return emptyList()
        val fresh = scan.games.map { it.franchiseId to it.itadGameId }.toSet()
        return runCatching { snapshotStore.get() }.getOrDefault(emptyList())
            .filter { it.franchiseId in scan.failed && it.country == country && (it.franchiseId to it.itadGameId) !in fresh }
    }

    private suspend fun onSaleIn(country: String): OnSaleScan = coroutineScope {
        // Newest-followed first, bounded — a heavily-followed user can't fan out into hundreds of round-trips.
        val followed = followedFranchiseRepository.getFollowed()
            .sortedByDescending { it.addedAtMs }
            .take(MAX_FOLLOWED_CHECKED)
        if (followed.isEmpty()) return@coroutineScope OnSaleScan(emptyList(), emptySet())

        val results = followed.map { franchise ->
            async {
                val result = try {
                    onSaleGamesFor(franchise, country)
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Throwable) {
                    null
                }
                franchise.franchiseId to result
            }
        }.awaitAll()
        OnSaleScan(
            games = results.flatMap { (_, result) -> result?.games.orEmpty() },
            failed = results.filter { (_, result) -> result == null || !result.complete }.map { it.first }.toSet(),
        )
    }

    override suspend fun seedSeen(franchiseId: Long) {
        // Use the real follow (for name) if present, else a minimal stand-in — only the signature matters here.
        val franchise = followedFranchiseRepository.getFollowed().firstOrNull { it.franchiseId == franchiseId }
            ?: FollowedFranchise(franchiseId, "", 0L)
        val country = regionRepository.getSelectedCountryCode()
        val signatures = runCatching { onSaleGamesFor(franchise, country).games }.getOrDefault(emptyList())
            .map { it.signature }
            .toSet()
        if (signatures.isNotEmpty()) {
            // Merge (not replace): other franchises' already-seen signatures must survive. The stored country is
            // kept, so a switch the next poll hasn't seen yet still makes it take note rather than alert.
            runCatching { seenStore.replace(seenStore.get() + signatures, seenStore.country() ?: country) }
        }
    }

    private suspend fun onSaleGamesFor(franchise: FollowedFranchise, country: String): FranchiseScan = coroutineScope {
        val games = igdbRepository.fetchFranchiseGames(franchise.franchiseId, FRANCHISE_GAMES_LIMIT)

        // Drop untracked games up front — no Steam app id means no possible ITAD lookup.
        val withSteamId = games.filter { it.steamAppId != null }
        if (withSteamId.isEmpty()) return@coroutineScope FranchiseScan(emptyList(), complete = true)

        // Resolve ITAD ids concurrently (cached + rate-limited in the client), keeping only the resolved. A lookup
        // that failed (rather than found no match) leaves the franchise incomplete: the rest still count.
        val lookups: List<Pair<IgdbGame, Result<String?>>> = withSteamId
            .map { game ->
                async {
                    game to try {
                        Result.success(gamesRepository.lookUpGameIdBySteamAppId(game.steamAppId!!, game.name))
                    } catch (error: CancellationException) {
                        throw error
                    } catch (t: Throwable) {
                        Result.failure(t)
                    }
                }
            }
            .awaitAll()
        val complete = lookups.none { (_, result) -> result.isFailure }
        val tracked: List<Pair<IgdbGame, String>> = lookups.mapNotNull { (game, result) -> result.getOrNull()?.let { game to it } }
        if (tracked.isEmpty()) return@coroutineScope FranchiseScan(emptyList(), complete)

        val priceByItadId = gamesRepository.getGamePrices(tracked.map { it.second }.distinct())
            .associateBy { it.gameId }

        val onSale = tracked.mapNotNull { (game, itadId) ->
            val price = priceByItadId[itadId] ?: return@mapNotNull null
            val cut = price.bestCutPercent ?: return@mapNotNull null // null best fields ⇒ no current deal
            val priceValue = price.bestPriceValue ?: return@mapNotNull null
            if (cut <= 0) return@mapNotNull null // a 0% "deal" isn't a sale worth surfacing
            FranchiseSaleGame(
                franchiseId = franchise.franchiseId,
                franchiseName = franchise.name,
                igdbGameId = game.id,
                itadGameId = itadId,
                title = game.name,
                cutPercent = cut,
                priceValue = priceValue,
                priceDenominated = price.bestPriceDenominated.orEmpty(),
                country = country,
            )
        }
        FranchiseScan(onSale, complete)
    }

    /** One franchise's on-sale games; [complete] is false when some of its games couldn't be looked up. */
    private class FranchiseScan(val games: List<FranchiseSaleGame>, val complete: Boolean)

    /** Every checked franchise's on-sale games, and the franchises that failed or were only partly read. */
    private class OnSaleScan(val games: List<FranchiseSaleGame>, val failed: Set<Long>)

    private companion object {
        const val MAX_FOLLOWED_CHECKED = 10
        const val FRANCHISE_GAMES_LIMIT = 30
        const val FOLLOWED_DEAL_ID_PREFIX = "followeddeal:"
    }
}
