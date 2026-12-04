package pm.bam.gamedeals.widget

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Each home-screen widget drawn for real, for real-device runs: this test hosts the widget like a launcher does, at
 * the sizes launchers hand out and at normal and large text, and lets the phone's own software lay out its views. Nothing may be
 * cut off by the widget's edge or squeezed out of its box. A picture of each case is saved to the app's external
 * files folder (`widget-shots/`) for the lab run's artifacts.
 */
@RunWith(AndroidJUnit4::class)
class WidgetRenderTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager = AppWidgetManager.getInstance(context)
    private lateinit var host: AppWidgetHost
    private var originalFontScale: String = "1.0"

    /** The phone's user this app runs as ("--user current" gets the shell command killed on some versions). */
    private val userId = android.os.Process.myUid() / 100_000

    @Before
    fun setUp() {
        originalFontScale = shell("settings get system font_scale").trim().takeIf { it.isNotEmpty() && it != "null" } ?: "1.0"
        shell("appwidget grantbind --package ${context.packageName} --user $userId")
        instrumentation.runOnMainSync { host = AppWidgetHost(context, HOST_ID).apply { startListening() } }
    }

    @After
    fun tearDown() {
        shell("settings put system font_scale $originalFontScale")
        instrumentation.runOnMainSync {
            host.appWidgetIds.forEach(host::deleteAppWidgetId)
            host.stopListening()
        }
        shell("appwidget revokebind --package ${context.packageName} --user $userId")
    }

    @Test
    fun the_sale_countdown_widget_fits_at_every_common_size_and_text_size() =
        check("countdown", SaleCountdownWidgetReceiver::class.java, ONE_ROW_SIZES)

    @Test
    fun the_free_games_widget_fits_at_every_common_size_and_text_size() =
        check("free-games", FreeGamesWidgetReceiver::class.java, BLOCK_SIZES)

    @Test
    fun the_waitlist_deals_widget_fits_at_every_common_size_and_text_size() =
        check("waitlist", WaitlistDealsWidgetReceiver::class.java, BLOCK_SIZES)

    private fun check(name: String, receiver: Class<*>, sizesDp: List<Pair<Int, Int>>) {
        val provider = ComponentName(context, receiver)
        val info = manager.getInstalledProvidersForPackage(context.packageName, null).single { it.provider == provider }
        val problems = mutableListOf<String>()
        // Large text and zoom: up to 200%, the largest font Android offers.
        for (fontScale in listOf("1.0", "1.3", "2.0")) {
            shell("settings put system font_scale $fontScale")
            for ((widthDp, heightDp) in sizesDp) {
                val case = "$name ${widthDp}x${heightDp}dp font $fontScale"
                val id = host.allocateAppWidgetId()
                assertTrue("the test may bind widgets", manager.bindAppWidgetIdIfAllowed(id, provider, options(widthDp, heightDp)))
                ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
                    lateinit var view: AppWidgetHostView
                    var contentWidthDp = widthDp
                    var contentHeightDp = heightDp
                    scenario.onActivity { activity ->
                        val density = activity.resources.displayMetrics.density
                        view = host.createView(activity, id, info)
                        // Launchers give a widget that targets Android 12+ the whole cell, with no default padding around it.
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) view.setPadding(0, 0, 0, 0)
                        // Before that they pad every widget (8 dp a side) and tell it the cell's size minus the padding.
                        contentWidthDp = widthDp - ((view.paddingLeft + view.paddingRight) / density).toInt()
                        contentHeightDp = heightDp - ((view.paddingTop + view.paddingBottom) / density).toInt()
                        activity.setContentView(FrameLayout(activity).apply {
                            addView(view, FrameLayout.LayoutParams((widthDp * density).toInt(), (heightDp * density).toInt()))
                        })
                    }
                    if (contentWidthDp != widthDp || contentHeightDp != heightDp) {
                        manager.updateAppWidgetOptions(id, options(contentWidthDp, contentHeightDp))
                        Thread.sleep(1_000)
                    }
                    // The bind asks the widget for an update; wait until its views arrive and settle.
                    val texts = waitForTexts(scenario) { view }
                    if (texts.isEmpty()) {
                        problems += "$case: no text drawn within 20 s"
                    } else {
                        scenario.onActivity { problems += clipped(view).map { "$case: $it" } }
                    }
                    scenario.onActivity { save(view, "$name-${widthDp}x$heightDp-font$fontScale") }
                }
                instrumentation.runOnMainSync { host.deleteAppWidgetId(id) }
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    private fun options(widthDp: Int, heightDp: Int) = Bundle().apply {
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, widthDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, widthDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, heightDp)
        putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, heightDp)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(widthDp.toFloat(), heightDp.toFloat())))
        }
    }

    /** Visible, non-empty texts in the widget, once the same set has been seen twice in a row. */
    private fun waitForTexts(scenario: ActivityScenario<ComponentActivity>, view: () -> View): List<String> {
        var last: List<String> = emptyList()
        repeat(40) {
            Thread.sleep(500)
            var now: List<String> = emptyList()
            scenario.onActivity {
                val v = view()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && v.paddingLeft + v.paddingTop + v.paddingRight + v.paddingBottom > 0) {
                    v.setPadding(0, 0, 0, 0)
                }
                now = textViews(v).map { it.text.toString() }
            }
            if (now.isNotEmpty() && now == last) return now
            last = now
        }
        return last
    }

    /** Text views that are cut off by the widget's edge, need more height than they have, or lose almost all their text. */
    private fun clipped(root: View): List<String> {
        val rootRect = Rect().also { root.getGlobalVisibleRect(it) }
        return textViews(root).mapNotNull { text ->
            val label = "\"${text.text}\""
            val rect = Rect()
            val shown = text.getGlobalVisibleRect(rect)
            val layout = text.layout
            val available = text.height - text.totalPaddingTop - text.totalPaddingBottom
            val ellipsized = layout?.let { l -> (0 until l.lineCount).sumOf { l.getEllipsisCount(it) } } ?: 0
            when {
                !shown -> "$label is not visible at all"
                !rootRect.contains(rect) || rect.height() < text.height || rect.width() < text.width ->
                    "$label is cut off by the widget's edge (shows ${rect.width()}×${rect.height()} of ${text.width}×${text.height} px)"
                layout != null && layout.height > available + 1 ->
                    "$label needs ${layout.height} px of height but has $available px"
                ellipsized > 0 && text.text.length - ellipsized < 4 ->"$label is squeezed to \"${text.text.take(text.text.length - ellipsized)}…\""
                else -> null
            }
        }
    }

    private fun textViews(view: View): List<TextView> = when {
        view is TextView && view.visibility == View.VISIBLE && view.isShown && view.text.isNotBlank() -> listOf(view)
        view is ViewGroup && view.visibility == View.VISIBLE -> (0 until view.childCount).flatMap { textViews(view.getChildAt(it)) }
        else -> emptyList()
    }

    private fun save(view: View, name: String) {
        if (view.width == 0 || view.height == 0) return
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val dir = File(context.getExternalFilesDir(null), "widget-shots").apply { mkdirs() }
        File(dir, "$name.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).bufferedReader().readText()
        }

    private companion object {
        const val HOST_ID = 4_242

        /**
         * Sizes launchers actually hand out (dp). They snap widgets to whole cells: on phones a cell is roughly 70 to 100 dp
         * wide and 80 to 120 dp tall, depending on the grid; on tablets one cell can be 120 dp. The widgets' declared minimum
         * (110 dp) never shows on a phone, because two cells are always wider.
         */
        val ONE_ROW_SIZES = listOf(120 to 110, 150 to 80, 180 to 100, 250 to 100, 330 to 100, 330 to 200)
        val BLOCK_SIZES = listOf(120 to 120, 150 to 160, 180 to 200, 330 to 200, 330 to 320)
    }
}
