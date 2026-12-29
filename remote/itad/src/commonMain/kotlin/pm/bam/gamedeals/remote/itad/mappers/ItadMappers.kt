package pm.bam.gamedeals.remote.itad.mappers

import kotlinx.collections.immutable.toImmutableList
import kotlin.time.Instant
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.models.isFreeWithoutDiscount
import pm.bam.gamedeals.remote.itad.models.ItadDeal
import pm.bam.gamedeals.remote.itad.models.ItadGamePrices
import pm.bam.gamedeals.remote.itad.models.ItadGameSearchResult
import pm.bam.gamedeals.remote.itad.models.ItadMoney
import pm.bam.gamedeals.remote.itad.models.ItadPriceHistoryEntry
import pm.bam.gamedeals.remote.itad.models.ItadShop
import pm.bam.gamedeals.remote.itad.models.RemoteItadDealEntry
import pm.bam.gamedeals.remote.itad.models.RemoteItadDealsGame
import pm.bam.gamedeals.remote.itad.models.RemoteItadGameInfo
import pm.bam.gamedeals.remote.itad.models.RemoteItadGamePrices
import pm.bam.gamedeals.remote.itad.models.RemoteItadHistoryEntry
import pm.bam.gamedeals.remote.itad.models.RemoteItadPrice
import pm.bam.gamedeals.remote.itad.models.RemoteItadSearchGame
import pm.bam.gamedeals.remote.itad.models.RemoteItadShop
import pm.bam.gamedeals.remote.itad.models.RemoteItadShopRef
import pm.bam.gamedeals.remote.itad.models.toGameArtwork
import pm.bam.gamedeals.domain.models.GameArtwork

internal fun RemoteItadPrice.toItadMoney(): ItadMoney =
    ItadMoney(amount = amount, currency = currency)

internal fun RemoteItadShopRef.toItadShop(): ItadShop =
    ItadShop(id = id, name = name)

/**
 * Bridge an ITAD shop into the app's domain [Store]. ITAD shop ids are already integers (so they
 * map straight onto `storeID`); ITAD's shops endpoint doesn't carry the banner/logo/icon triple
 * CheapShark provided, so [Store.StoreImages] is left blank for now (logos arrive in a later phase).
 */
internal fun RemoteItadShop.toStore(): Store =
    Store(
        storeID = id,
        storeName = title,
        isActive = true,
        images = Store.StoreImages(banner = "", logo = "", icon = ""),
        iconUrl = "",
    )

internal fun RemoteItadShop.toItadShop(): ItadShop =
    ItadShop(id = id, name = title)

internal fun RemoteItadDealEntry.toItadDeal(gameId: String, gameTitle: String, artwork: GameArtwork = GameArtwork()): ItadDeal =
    ItadDeal(
        gameId = gameId,
        gameTitle = gameTitle,
        shop = shop.toItadShop(),
        price = price.toItadMoney(),
        regular = regular?.toItadMoney(),
        cutPercent = cut,
        url = url,
        storeLow = storeLow?.toItadMoney(),
        artwork = artwork,
        // A game that is simply free keeps ITAD's "H" off: there is no deal to mark (a new low "N" still counts).
        isLowestEver = flag.isNewHistoryLowFlag() || (flag.isHistoryLowFlag() && !isFreeWithoutDiscount(price.amount, cut)),
        isNewHistoricalLow = flag.isNewHistoryLowFlag(),
        isStoreLow = flag.isStoreLowFlag(),
        hasVoucher = voucher.isVoucherPresent(),
        expiryEpochMs = expiry?.let { runCatching { Instant.parse(it).toEpochMilliseconds() }.getOrNull() },
        platforms = copyPlatforms(),
    )

/** The systems this offer's store lists, and whether the copy is for Steam (sold by Steam, or a key that activates there). */
internal fun RemoteItadDealEntry.copyPlatforms(): CopyPlatforms = CopyPlatforms.of(
    mac = platforms.orEmpty().any { it.id == ITAD_PLATFORM_MAC },
    linux = platforms.orEmpty().any { it.id == ITAD_PLATFORM_LINUX },
    steam = shop.id == ITAD_STEAM_ID || drm.orEmpty().any { it.id == ITAD_STEAM_ID },
)

/** ITAD's ids in a deal's `platforms` list and its `platform` filter. */
internal const val ITAD_PLATFORM_MAC = 2
internal const val ITAD_PLATFORM_LINUX = 3

/** Steam's id both as a shop and as a DRM. */
internal const val ITAD_STEAM_ID = 61

/**
 * ITAD's deal `flag` marks a price at its all-time low: `"N"` (just hit a new historical low) or
 * `"H"` (currently at the historical low). Any other value (incl. `"S"` and `null`) is not (#255).
 */
internal fun String?.isHistoryLowFlag(): Boolean = this == "N" || this == "H"

/** ITAD `flag == "N"`: the price *just* hit a new all-time low (drives the new-low "N" badge). */
internal fun String?.isNewHistoryLowFlag(): Boolean = this == "N"

/** ITAD `flag == "S"`: the lowest price this specific store has ever offered (drives the store-low "S" badge). */
internal fun String?.isStoreLowFlag(): Boolean = this == "S"

/** A deal carries a voucher when ITAD returns a non-blank `voucher` code (drives the scissors badge). */
internal fun String?.isVoucherPresent(): Boolean = !this.isNullOrBlank()

/**
 * ITAD `type` strings for the game-like products this game-deals app surfaces — `"game"`, `"dlc"`,
 * `"package"` (ITAD int ids 1/2/3). Used as an **allow-list** on the string-typed endpoints
 * (`/games/search/v1`, `/games/info/v2`, bundle tier games): ITAD reports these names for real games but
 * leaves **software/hardware (and soundtracks/drivers) as `null`** there — so keeping only these known
 * types is the only reliable way to drop non-games on those surfaces. (The `/deals/v2` chokepoint instead
 * uses the reliable server-side int `type` filter, since its response carries no per-item type.)
 */
internal val GAME_LIKE_PRODUCT_TYPES: Set<String> = setOf("game", "dlc", "package")

/**
 * Whether an ITAD `type` string names a game-like product (Game/DLC/Package) the app keeps on the
 * string-typed surfaces. **Fail-closed:** a null/blank/unrecognised type returns `false` (dropped) —
 * software/hardware report a null type here, so they would otherwise slip through. Callers that read the
 * type from a *best-effort* fetch must guard the failed-fetch case separately (keep) before applying this.
 */
internal fun String?.isGameLikeProductType(): Boolean =
    this?.lowercase()?.let { it in GAME_LIKE_PRODUCT_TYPES } ?: false

/** One game's best current deal from `/deals/v2` (singular `deal` + game-level `assets`). */
internal fun RemoteItadDealsGame.toItadDeal(): ItadDeal =
    deal.toItadDeal(gameId = id, gameTitle = title, artwork = assets.toGameArtwork())

internal fun RemoteItadSearchGame.toItadGameSearchResult(steamAppId: Int? = null): ItadGameSearchResult =
    ItadGameSearchResult(
        id = id,
        title = title,
        slug = slug,
        steamAppId = steamAppId,
        artwork = assets.toGameArtwork(),
    )

/** `/games/info/v2` carries the same header fields as a search game, so reduce it to the lightweight identity used for deal/game headers. */
internal fun RemoteItadGameInfo.toItadGameSearchResult(): ItadGameSearchResult =
    ItadGameSearchResult(
        id = id,
        title = title,
        slug = slug,
        steamAppId = appid,
        artwork = assets.toGameArtwork(),
    )

internal fun RemoteItadGamePrices.toItadGamePrices(): ItadGamePrices =
    ItadGamePrices(
        gameId = id,
        historyLowAll = historyLow?.all?.toItadMoney(),
        deals = deals.map { it.toItadDeal(gameId = id, gameTitle = "") }.toImmutableList(),
    )

/** Returns null for history rows without a deal (ITAD emits gaps when a game left every shop's sale). */
internal fun RemoteItadHistoryEntry.toItadPriceHistoryEntry(): ItadPriceHistoryEntry? =
    deal?.let {
        ItadPriceHistoryEntry(
            timestamp = timestamp,
            shop = shop.toItadShop(),
            price = it.price.toItadMoney(),
            regular = it.regular?.toItadMoney(),
            cutPercent = it.cut,
        )
    }
