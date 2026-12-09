package pm.bam.gamedeals

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import kotlinx.collections.immutable.persistentMapOf
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Deal
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.models.Store.StoreImages
import pm.bam.gamedeals.feature.home.ui.DealSwipeBenchmarkDeck
import java.io.File

/**
 * Benchmark build only. The swipe deck with 40 fixed cards and plain coloured art, the same deck the debug-build
 * smoothness test swipes, so the two builds can be compared on the same phone. Started by SwipeDeckBenchmark in
 * :baselineprofile.
 */
class SwipeDeckBenchmarkActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val arts = ART_COLOURS.mapIndexed { index, colour -> art(index, colour) }
        val deck = (0 until CARDS).map { index -> deal(index, arts[index % arts.size]) }
        setContent {
            GameDealsTheme { DealSwipeBenchmarkDeck(cards = deck, stores = STORES) }
        }
    }

    private fun deal(index: Int, art: String) = Deal(
        dealID = "d-$index", title = "Game number $index with a longer title", storeID = 61, gameID = "game-$index",
        salePriceValue = 5.0, salePriceDenominated = "$5.00", normalPriceValue = 20.0, normalPriceDenominated = "$20.00",
        isOnSale = true, savings = 75.0, artwork = GameArtwork(banner600 = art),
    )

    private fun art(index: Int, colour: Int): String {
        val file = File(cacheDir, "swipe-art-$index.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(600, 338, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return Uri.fromFile(file).toString()
    }

    private companion object {
        const val CARDS = 40
        val ART_COLOURS = listOf(Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.CYAN, Color.YELLOW, Color.DKGRAY, Color.LTGRAY)
        val STORES = persistentMapOf(61 to Store(storeID = 61, storeName = "Steam", isActive = true, images = StoreImages("", "", "")))
    }
}
