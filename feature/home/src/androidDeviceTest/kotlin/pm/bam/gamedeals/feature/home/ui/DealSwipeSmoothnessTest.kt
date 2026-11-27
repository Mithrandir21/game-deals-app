package pm.bam.gamedeals.feature.home.ui

import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import pm.bam.gamedeals.common.ui.signals.LocalGameSignals
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Deal
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.models.Store.StoreImages
import pm.bam.gamedeals.domain.repositories.signals.GameSignalsRepository
import pm.bam.gamedeals.feature.home.ui.DealSwipeViewModel.State
import pm.bam.gamedeals.feature.home.ui.DealSwipeViewModel.Status
import java.io.File
import java.util.concurrent.atomic.AtomicInteger

/**
 * How smoothly the swipe deck moves on this phone, for real-device runs (Bam's bar, 2026-11-25: under 10% janky frames
 * while swiping 30 cards on a cheap phone). Real finger swipes at real speed, with animations on and art decoded for
 * every card, measured by Android's own frame counter. Emulators draw in software, so there the numbers are only logged.
 */
class DealSwipeSmoothnessTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private var originalAnimatorScale = "1.0"

    @Before
    fun setUp() {
        originalAnimatorScale = shell("settings get global animator_duration_scale").trim().takeIf { it.isNotEmpty() && it != "null" } ?: "1.0"
        shell("settings put global animator_duration_scale 1")
    }

    @After
    fun tearDown() {
        shell("settings put global animator_duration_scale $originalAnimatorScale")
    }

    @Test
    fun swiping_thirty_cards_keeps_janky_frames_under_ten_percent() {
        val arts = ART_COLOURS.mapIndexed { index, colour -> art(index, colour) }
        val deck = (0 until 40).map { index -> deal(index, arts[index % arts.size]) }
        val signals = object : GameSignalsRepository {
            override suspend fun getSignals(gameIds: Collection<String>) = emptyMap<String, GameSignals>()
        }

        val taken = AtomicInteger() // cards the deck let go: tells a phone that drew nothing apart from one that got no swipes
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    var state by remember { mutableStateOf(State(status = Status.READY, cards = deck.toImmutableList())) }
                    val dropTop = { taken.incrementAndGet(); state = state.copy(cards = state.cards.drop(1).toImmutableList()) }
                    GameDealsTheme {
                        CompositionLocalProvider(LocalGameSignals provides signals) {
                            DealSwipeContent(
                                state = state,
                                stores = STORES,
                                onBack = {}, onOpen = {},
                                onSwipeRight = { dropTop() }, onSwipeLeft = { dropTop() },
                                onUndo = {}, onRetry = {}, onSignIn = {},
                            )
                        }
                    }
                }
            }
            Thread.sleep(2_000)
            var width = 0
            var height = 0
            scenario.onActivity { width = it.window.decorView.width; height = it.window.decorView.height }

            shell("dumpsys gfxinfo ${context.packageName} reset")
            repeat(SWIPES) { swipe ->
                val y = height * 45 / 100
                if (swipe % 2 == 0) shell("input swipe ${width / 4} $y ${width * 9 / 10} $y 220")
                else shell("input swipe ${width * 3 / 4} $y ${width / 10} $y 220")
                Thread.sleep(450)
            }
            val report = shell("dumpsys gfxinfo ${context.packageName}")

            val total = Regex("""Total frames rendered: (\d+)""").find(report)?.groupValues?.get(1)?.toInt() ?: 0
            val janky = Regex("""Janky frames: (\d+) \(([\d.]+)%\)""").find(report)
            val jankyPercent = janky?.groupValues?.get(2)?.toDouble() ?: 100.0
            Log.i(TAG, "${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT}: $total frames, ${janky?.groupValues?.get(1)} janky ($jankyPercent%), ${taken.get()} cards taken")

            assumeFalse("emulator: frame timing isn't meaningful", isEmulator())
            assertTrue("only $total frames drawn for $SWIPES swipes (${taken.get()} cards taken)", total >= SWIPES * 5)
            assertTrue("$jankyPercent% janky frames over $total frames ($MAX_JANKY_PERCENT% allowed)", jankyPercent < MAX_JANKY_PERCENT)
        }
    }

    private fun deal(index: Int, art: String) = Deal(
        dealID = "d-$index", title = "Game number $index with a longer title", storeID = 61, gameID = "game-$index",
        salePriceValue = 5.0, salePriceDenominated = "$5.00", normalPriceValue = 20.0, normalPriceDenominated = "$20.00",
        isOnSale = true, savings = 75.0, artwork = GameArtwork(banner600 = art),
    )

    private fun art(index: Int, colour: Int): String {
        val file = File(context.cacheDir, "swipe-art-$index.png")
        if (!file.exists()) {
            val bitmap = Bitmap.createBitmap(600, 338, Bitmap.Config.ARGB_8888).apply { eraseColor(colour) }
            file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        return Uri.fromFile(file).toString()
    }

    private fun isEmulator() = Build.HARDWARE in setOf("ranchu", "goldfish") || Build.FINGERPRINT.contains("generic")

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).bufferedReader().readText()
        }

    private companion object {
        const val TAG = "DealSwipeSmoothness"
        const val SWIPES = 30
        const val MAX_JANKY_PERCENT = 10.0
        val ART_COLOURS = listOf(Color.RED, Color.BLUE, Color.GREEN, Color.MAGENTA, Color.CYAN, Color.YELLOW, Color.DKGRAY, Color.LTGRAY)
        val STORES = persistentMapOf(61 to Store(storeID = 61, storeName = "Steam", isActive = true, images = StoreImages("", "", "")))
    }
}
