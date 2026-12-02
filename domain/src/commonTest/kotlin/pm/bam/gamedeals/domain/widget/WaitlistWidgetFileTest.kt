package pm.bam.gamedeals.domain.widget

import kotlinx.serialization.json.Json
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.WaitlistDisplayItem
import pm.bam.gamedeals.domain.models.WaitlistDisplaySnapshot
import kotlin.test.Test
import kotlin.test.assertEquals

// The exact text WaitlistWidgetExport (iosMain) writes for the Swift widget to decode. iosApp/GameDealsWidgetTests/WaitlistDealsFileTests.swift
// decodes these same strings, so a change here must be made there too. It lives in commonTest so every platform's test run, CI included, checks it.
// The Json setup copies the export's own, which is private.
class WaitlistWidgetFileTest {

    private val json = Json { encodeDefaults = true }

    @Test
    fun signed_in_with_a_discounted_game_writes_the_fields_and_prices_the_widget_reads() {
        val snapshot = WaitlistDisplaySnapshot(items = listOf(hades, fullPrice, removed), regionCode = "GB", refreshedAtEpochMs = 1_764_600_000_000)

        val file = encode(buildWaitlistWidgetData(signedIn = true, region = "GB", snapshot = snapshot, waitlistedIds = setOf("hades", "full-price")))

        assertEquals(
            """{"signedIn":true,"loaded":true,"waitlistCount":2,"deals":[{"gameId":"hades","title":"Hades","price":"£4.99","regular":"£19.99",""" +
                """"discountPercent":75,"shop":"Steam","atHistoricalLow":true,"thumbnailUrl":"https://cdn.example/hades.jpg"}],"refreshedAtEpochMs":1764600000000}""",
            file,
        )
    }

    @Test
    fun signed_out_writes_a_signed_out_file() {
        val snapshot = WaitlistDisplaySnapshot(items = listOf(hades), regionCode = "GB", refreshedAtEpochMs = 1)

        val file = encode(buildWaitlistWidgetData(signedIn = false, region = "GB", snapshot = snapshot, waitlistedIds = setOf("hades")))

        assertEquals("""{"signedIn":false,"loaded":false,"waitlistCount":0,"deals":[],"refreshedAtEpochMs":0}""", file)
    }

    @Test
    fun an_empty_waitlist_writes_a_zero_count_even_when_the_snapshot_still_holds_removed_games() {
        val snapshot = WaitlistDisplaySnapshot(items = listOf(removed), regionCode = "GB", refreshedAtEpochMs = 7)

        val file = encode(buildWaitlistWidgetData(signedIn = true, region = "GB", snapshot = snapshot, waitlistedIds = emptySet()))

        assertEquals("""{"signedIn":true,"loaded":true,"waitlistCount":0,"deals":[],"refreshedAtEpochMs":7}""", file)
    }

    private fun encode(data: WaitlistWidgetData) = json.encodeToString(WaitlistWidgetData.serializer(), data)

    private val hades = WaitlistDisplayItem(
        gameId = "hades",
        title = "Hades",
        artwork = GameArtwork(banner300 = "https://cdn.example/hades.jpg"),
        bestPriceDenominated = "£4.99",
        bestRegularDenominated = "£19.99",
        bestShopName = "Steam",
        discountPercent = 75,
        bestPriceValue = 4.99,
        historicalLowValue = 4.99,
    )

    private val fullPrice = WaitlistDisplayItem(gameId = "full-price", title = "Full Price", bestPriceDenominated = "£9.99", discountPercent = 0, bestPriceValue = 9.99)

    private val removed = WaitlistDisplayItem(gameId = "removed", title = "Removed", bestPriceDenominated = "£1.00", discountPercent = 90, bestPriceValue = 1.0)
}
