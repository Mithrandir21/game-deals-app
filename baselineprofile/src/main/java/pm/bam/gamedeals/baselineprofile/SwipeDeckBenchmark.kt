package pm.bam.gamedeals.baselineprofile

import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * How smoothly the swipe deck moves in the optimised build (R8, not debuggable), on the same 40 fixed cards and with
 * the same 30 swipes as the debug-build smoothness test, so the two can be compared on one phone. The janky-frame
 * share comes from the same counter that test reads (`dumpsys gfxinfo`) and is logged under the tag
 * "SwipeDeckBenchmark", one line per run; FrameTimingMetric adds frame times.
 *
 * The deck is a benchmark-build-only screen (app/src/benchmarkRelease), because the real deck needs a signed-in
 * account. Run: `./gradlew :baselineprofile:connectedBenchmarkReleaseAndroidTest
 * -Pandroid.testInstrumentationRunnerArguments.class=pm.bam.gamedeals.baselineprofile.SwipeDeckBenchmark`.
 */
@RunWith(AndroidJUnit4::class)
class SwipeDeckBenchmark {

    @get:Rule
    val rule = MacrobenchmarkRule()

    /** Just after an install: only the shipped baseline profile is compiled ahead of time. */
    @Test
    fun swipeBaselineProfile() = swipe(CompilationMode.Partial())

    /** Once the phone has compiled the whole app, the best a user gets. */
    @Test
    fun swipeFullyCompiled() = swipe(CompilationMode.Full())

    private fun swipe(mode: CompilationMode) = rule.measureRepeated(
        packageName = APP_PACKAGE,
        metrics = listOf(FrameTimingMetric()),
        compilationMode = mode,
        // No startup mode: the measured block runs in the process the setup started (see HomeScrollBenchmark).
        startupMode = null,
        iterations = 3,
        setupBlock = {
            killProcess()
            startActivityAndWait(Intent().setClassName(APP_PACKAGE, "$APP_PACKAGE.SwipeDeckBenchmarkActivity"))
            device.wait(Until.hasObject(By.pkg(APP_PACKAGE).descContains(card(0))), 10_000)
                || error("The swipe deck didn't show its first card.")
            SystemClock.sleep(2_000) // as the debug test: let the first art decode before counting
        },
    ) {
        swipeThirtyCards(mode)
    }

    private fun MacrobenchmarkScope.swipeThirtyCards(mode: CompilationMode) {
        val width = device.displayWidth
        val y = device.displayHeight * 45 / 100
        device.executeShellCommand("dumpsys gfxinfo $APP_PACKAGE reset")
        repeat(SWIPES) { swipe ->
            // Start near the middle, as the debug test does, so a tablet's narrower, centred card is under the finger.
            if (swipe % 2 == 0) swipe(fromX = width * 2 / 5, toX = width * 19 / 20, y = y)
            else swipe(fromX = width * 3 / 5, toX = width / 20, y = y)
            SystemClock.sleep(450)
        }
        val report = device.executeShellCommand("dumpsys gfxinfo $APP_PACKAGE")

        val total = Regex("""Total frames rendered: (\d+)""").find(report)?.groupValues?.get(1)?.toInt() ?: 0
        val janky = Regex("""Janky frames: (\d+) \(([\d.]+)%\)""").find(report)
        // The card under the top one is drawn too, so the last swiped card must also be gone.
        val top = device.hasObject(By.pkg(APP_PACKAGE).descContains(card(SWIPES))) &&
            !device.hasObject(By.pkg(APP_PACKAGE).descContains(card(SWIPES - 1)))
        Log.i(
            TAG,
            "${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT} $mode: $total frames, " +
                "${janky?.groupValues?.get(1)} janky (${janky?.groupValues?.get(2)}%), card ${SWIPES + 1} on top: $top",
        )
        check(top) { "After $SWIPES swipes card ${SWIPES + 1} isn't on top, so some swipes didn't take a card." }
        check(total >= SWIPES * 5) { "Only $total frames drawn for $SWIPES swipes." }
    }

    /**
     * The debug test's finger drag: 220 ms in 20 steps, injected the same way. UiAutomator's own swipe moves at its
     * own pace (much slower on an emulator), so it would not compare.
     */
    private fun swipe(fromX: Int, toX: Int, y: Int) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val down = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, time: Long) {
            val event = MotionEvent.obtain(down, time, action, x, y.toFloat(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            automation.injectInputEvent(event, true)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, fromX.toFloat(), down)
        for (step in 1..SWIPE_STEPS) {
            val time = down + SWIPE_MS * step / SWIPE_STEPS
            SystemClock.sleep((time - SystemClock.uptimeMillis()).coerceAtLeast(0))
            send(MotionEvent.ACTION_MOVE, fromX + (toX - fromX) * step / SWIPE_STEPS.toFloat(), time)
        }
        send(MotionEvent.ACTION_UP, toX.toFloat(), SystemClock.uptimeMillis())
    }

    private fun card(index: Int) = "Game number $index with"

    private companion object {
        const val TAG = "SwipeDeckBenchmark"
        const val SWIPES = 30
        const val SWIPE_MS = 220L
        const val SWIPE_STEPS = 20
    }
}
