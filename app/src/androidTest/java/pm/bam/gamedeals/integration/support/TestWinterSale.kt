package pm.bam.gamedeals.integration.support

import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.repositories.wintersale.STEAM_SHOP_ID
import pm.bam.gamedeals.domain.repositories.wintersale.WINTER_SALE_HUB_STORES
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleDeal
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleDealPage
import pm.bam.gamedeals.domain.repositories.wintersale.SaleLook
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEvent
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEventRepository
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEventState
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleHiddenReason
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleHubSource
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleMoney
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSalePhase
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminderDecision
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleShelf
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleShopCount

/**
 * The Winter Sale for every device test, loaded with the app so no test reaches the live event file and every screen
 * built before a test starts sees the same source. When on: a sale that started yesterday and ends in nine days, by
 * the phone's own clock.
 */
object TestWinterSale : WinterSaleEventRepository {
    /** Off unless a test turns it on; off, the sale is hidden as if switched off in its event file. */
    @Volatile
    var onSale = false

    override suspend fun refresh(): WinterSaleEventState {
        if (!onSale) return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Disabled)
        val now = System.currentTimeMillis()
        val event = WinterSaleEvent("steam-winter-journey", now - 2 * DAY, now - DAY, now + 9 * DAY + HOUR, "Winter Sale guide", "Soon.", "On.", "Winter Sale", SaleLook.Winter)
        return WinterSaleEventState.Available(event, WinterSalePhase.OnSale, now, usingCachedDocument = false)
    }

    private const val HOUR = 60L * 60 * 1000
    private const val DAY = 24 * HOUR
}

internal object QuietReminder : WinterSaleReminder {
    override suspend fun sync() = Unit
    override suspend fun reconcile(state: WinterSaleEventState) = Unit
    override suspend fun cancel() = Unit
    override suspend fun onSummaryPosted() = Unit
    override suspend fun claimDelivery() = WinterSaleReminderDecision.Skip
    override suspend fun markDelivered() = Unit
}

/** ITAD's side of the sale: Steam with 33,646 deals, the other seven hub stores with 1,000 each, and three pages per shelf. */
internal object FakeItadSale : WinterSaleHubSource {
    private val names = mapOf(61 to "Steam", 35 to "GOG", 16 to "Epic Game Store", 6 to "Fanatical", 36 to "GreenManGaming",
        37 to "Humble Store", 20 to "GameBillet", 64 to "WinGameStore")

    override suspend fun shopCounts(country: String) =
        WINTER_SALE_HUB_STORES.map { WinterSaleShopCount(it, names.getValue(it), if (it == STEAM_SHOP_ID) 33_646 else 1_000) }

    override suspend fun deals(shelf: WinterSaleShelf, country: String, includeAdult: Boolean, offset: Int, limit: Int): WinterSaleDealPage {
        val shopId = (shelf as? WinterSaleShelf.Store)?.shopId ?: STEAM_SHOP_ID
        val label = when (shelf) {
            is WinterSaleShelf.Store -> names.getValue(shopId)
            WinterSaleShelf.AllTimeLows -> "Low"
            WinterSaleShelf.BigCuts -> "Cut"
        }
        val deals = (offset + 1..offset + limit).map { n ->
            WinterSaleDeal(
                gameId = "${shelf.key}-$n", title = "$label game $n", artwork = GameArtwork(), shopId = shopId, shopName = names.getValue(shopId),
                price = WinterSaleMoney(4.99, "GBP"), regular = WinterSaleMoney(19.99, "GBP"), cutPercent = 75, url = "https://itad.link/$n",
                voucher = null, flag = null, mature = false,
            )
        }
        return WinterSaleDealPage(deals, (offset + limit).takeIf { it < 3 * limit })
    }
}
