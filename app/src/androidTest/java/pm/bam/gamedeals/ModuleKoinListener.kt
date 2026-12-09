package pm.bam.gamedeals

import androidx.test.core.app.ApplicationProvider
import org.junit.runner.Description
import org.junit.runner.notification.RunListener
import org.koin.core.context.GlobalContext
import org.koin.core.context.stopKoin

/**
 * For lab runs, this test APK also carries every library module's device tests (`gamedeals.allDeviceTests` in
 * :app/build.gradle.kts). Those tests expect to start without Koin, and some start their own, but
 * [TestGameDealsApplication] starts the app's. So before each test class, this stops Koin for a library class and
 * starts the app's Koin again (with the app's startup work) for an app class, replacing any Koin a library test left
 * running. In a normal run every class is an app class and the app's Koin is already up.
 */
class ModuleKoinListener : RunListener() {

    override fun testSuiteStarted(description: Description) {
        val testClass = description.testClass ?: return
        val app = ApplicationProvider.getApplicationContext<TestGameDealsApplication>()
        val libraryTest = LIBRARY_TEST_PACKAGES.any { testClass.name.startsWith(it) }
        val running = GlobalContext.getOrNull()
        val appsOwn = running != null && running === app.appKoin
        when {
            libraryTest && appsOwn -> app.stopTestKoin()
            libraryTest && running != null -> stopKoin()
            !libraryTest && !appsOwn -> {
                if (running != null) stopKoin()
                app.startTestKoin()
            }
        }
    }

    private companion object {
        val LIBRARY_TEST_PACKAGES = listOf("pm.bam.gamedeals.common.ui.", "pm.bam.gamedeals.feature.")
    }
}
