package pm.bam.gamedeals

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * Phone makers' "dark mode for apps" settings (and Android's own "override force-dark") repaint apps that look light.
 * Game Deals draws its own light and dark themes, so a forced repaint could only make it look wrong. For real-device
 * runs: with force-dark switched on, the app must look the same as without it, with the phone in light and in dark mode.
 * Screenshots go to the app's external files folder (`forced-dark/`) for the lab run's artifacts.
 */
@RunWith(AndroidJUnit4::class)
class ForcedDarkTest {

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private var originalNightMode = "no"

    @Before
    fun setUp() {
        originalNightMode = shell("cmd uimode night").substringAfter("Night mode:", "no").trim().ifEmpty { "no" }
    }

    @After
    fun tearDown() {
        shell("setprop debug.hwui.force_dark false")
        shell("cmd uimode night $originalNightMode")
    }

    @Test
    fun forcing_dark_mode_on_the_app_changes_nothing_in_light_or_dark_mode() {
        val problems = mutableListOf<String>()
        for (night in listOf("no", "yes")) {
            shell("cmd uimode night $night")
            val own = meanLuminance(screenshot(forceDark = false, name = "night-$night-own"))
            val forced = meanLuminance(screenshot(forceDark = true, name = "night-$night-forced"))
            if (abs(own - forced) > MAX_DIFFERENCE) {
                problems += "with the phone's night mode '$night', force-dark changes the screen's brightness from $own to $forced"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /** The app's first screen, as the phone shows it. */
    private fun screenshot(forceDark: Boolean, name: String): Bitmap {
        shell("setprop debug.hwui.force_dark $forceDark")
        ActivityScenario.launch(MainActivity::class.java).use {
            Thread.sleep(SETTLE_MS)
            val shot = instrumentation.uiAutomation.takeScreenshot()
                ?: throw AssertionError("the phone gave no screenshot")
            val dir = File(context.getExternalFilesDir(null), "forced-dark").apply { mkdirs() }
            File(dir, "$name.png").outputStream().use { shot.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return shot
        }
    }

    /** Average brightness of the middle of the screen (no status or navigation bar), 0 to 255. */
    private fun meanLuminance(bitmap: Bitmap): Int {
        var total = 0L
        var count = 0
        for (y in bitmap.height * 15 / 100 until bitmap.height * 85 / 100 step 8) {
            for (x in 0 until bitmap.width step 8) {
                val p = bitmap.getPixel(x, y)
                total += (0.2126 * Color.red(p) + 0.7152 * Color.green(p) + 0.0722 * Color.blue(p)).toLong()
                count++
            }
        }
        return (total / count).toInt()
    }

    private fun shell(command: String): String =
        instrumentation.uiAutomation.executeShellCommand(command).use { pfd ->
            java.io.FileInputStream(pfd.fileDescriptor).bufferedReader().readText()
        }

    private companion object {
        /** A forced repaint of a light screen moves its brightness by well over 100; loading differences stay far below. */
        const val MAX_DIFFERENCE = 60
        const val SETTLE_MS = 4_000L
    }
}
