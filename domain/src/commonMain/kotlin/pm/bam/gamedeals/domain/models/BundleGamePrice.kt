package pm.bam.gamedeals.domain.models

import androidx.compose.runtime.Immutable

/**
 * Current best price + all-time low for a single game inside a bundle (Bundles redesign). Built from one
 * batched ITAD `/games/prices/v3` call over all the bundle's game ids; keyed by [gameId] for lookup against
 * a [Bundle.Tier]'s games on the detail screen. Best-effort and not cached — a game with no current deal is
 * either absent from the result or carries null `best*` fields (the UI shows "No current deal"), and the
 * "overall value" math skips the missing entries.
 *
 * All price fields are split into a raw `*Value` (for summing/comparison, in the region's currency) and a
 * denominated display string. `bestCutPercent` is the discount on the best deal (e.g. 76 → "-76%").
 */
@Immutable
data class BundleGamePrice(
    val gameId: String,
    val bestShopName: String?,
    val bestPriceValue: Double?,
    val bestPriceDenominated: String?,
    val bestCutPercent: Int?,
    /** Regular (pre-discount) price on the best deal — strike-through fodder; null when undiscounted. */
    val bestRegularDenominated: String? = null,
    /** ITAD deal flags on the best deal, so callers can render the same voucher / N / H / S badges as a [Deal]. */
    val bestHasVoucher: Boolean = false,
    val bestIsNewHistoricalLow: Boolean = false,
    val bestIsStoreLow: Boolean = false,
    /** The best deal is at the game's all-time low (ITAD flag "H", and also "N"). */
    val bestIsLowestEver: Boolean = false,
    val historicalLowValue: Double?,
    val historicalLowDenominated: String?,
    /** ITAD currency code (e.g. "EUR") of this region's prices — lets the VM format summed totals. */
    val currency: String? = null,
    /** The best deal's regular (undiscounted) price as a number, or its price when ITAD gives no regular one. */
    val bestRegularValue: Double? = null,
    /** The systems the best deal's store lists for its copy. */
    val bestPlatforms: CopyPlatforms = CopyPlatforms.Unknown,
)
