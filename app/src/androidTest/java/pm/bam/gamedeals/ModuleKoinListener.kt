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
 * starts the app's Koin again for an app class. In a normal run every class is an app class and Koin is already up.
 */
class ModuleKoinListener : RunListener() {

    override fun testSuiteStarted(description: Description) {
        val testClass = description.testClass ?: return
        val libraryTest = LIBRARY_TEST_PACKAGES.any { testClass.name.startsWith(it) }
        val running = GlobalContext.getOrNull() != null
        when {
            libraryTest && running -> stopKoin()
            !libraryTest && !running -> ApplicationProvider.getApplicationContext<TestGameDealsApplication>().startTestKoin()
        }
    }

    private companion object {
        val LIBRARY_TEST_PACKAGES = listOf("pm.bam.gamedeals.common.ui.", "pm.bam.gamedeals.feature.")
    }
}
