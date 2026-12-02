package pm.bam.gamedeals

import android.app.Application
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.test.runner.AndroidJUnitRunner

/**
 * Replaces the production [GameDealsApplication] with [TestGameDealsApplication] for
 * instrumented test runs. Wired via `testInstrumentationRunner` in `:app/build.gradle.kts`.
 */
class KoinTestRunner : AndroidJUnitRunner() {
    override fun onCreate(arguments: Bundle) {
        // Hands Koin over between app tests and library-module tests in lab runs; does nothing in normal runs.
        val listeners = listOfNotNull(arguments.getString("listener"), ModuleKoinListener::class.java.name)
        arguments.putString("listener", listeners.joinToString(","))
        super.onCreate(arguments)
    }

    override fun onStart() {
        // Xiaomi's HyperOS refuses to start the test's activities while the app has no window on screen ("display pop-up
        // windows while running in the background", app op 10021). Users always open the app from the foreground, so this
        // only matters for tests. Learned from DuoPoint's Test Lab runs.
        if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")) {
            uiAutomation.executeShellCommand("appops set ${targetContext.packageName} 10021 allow").close()
        }
        super.onStart()
    }

    override fun newApplication(cl: ClassLoader?, className: String?, context: Context?): Application =
        super.newApplication(cl, TestGameDealsApplication::class.java.name, context)
}
