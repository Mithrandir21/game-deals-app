package pm.bam.gamedeals

import pm.bam.gamedeals.integration.support.FakeItadSale
import pm.bam.gamedeals.integration.support.QuietReminder
import pm.bam.gamedeals.integration.support.TestWinterSale
import pm.bam.gamedeals.logging.Logger
import org.koin.core.context.GlobalContext
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import android.app.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import pm.bam.gamedeals.common.di.commonAndroidModule
import pm.bam.gamedeals.common.di.commonModule
import pm.bam.gamedeals.common.version.AppInfo
import pm.bam.gamedeals.common.ui.di.commonUiModule
import pm.bam.gamedeals.di.appModule
import pm.bam.gamedeals.di.testDatabaseOverridesModule
import pm.bam.gamedeals.di.testStorageOverridesModule
import pm.bam.gamedeals.di.testImageLoaderOverridesModule
import pm.bam.gamedeals.di.testNetworkOverridesModule
import pm.bam.gamedeals.domain.di.domainAndroidModule
import pm.bam.gamedeals.domain.di.domainModule
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEventRepository
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleHubSource
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleReminder
import pm.bam.gamedeals.feature.account.di.accountModule
import pm.bam.gamedeals.feature.appupdate.di.appUpdateModule
import pm.bam.gamedeals.feature.bundles.di.bundlesModule
import pm.bam.gamedeals.feature.deals.di.dealsModule
import pm.bam.gamedeals.feature.discover.di.discoverModule
import pm.bam.gamedeals.feature.game.di.gameModule
import pm.bam.gamedeals.feature.giveaways.di.giveawaysModule
import pm.bam.gamedeals.feature.home.di.homeModule
import pm.bam.gamedeals.feature.onboarding.di.onboardingModule
import pm.bam.gamedeals.feature.store.di.storeModule
import pm.bam.gamedeals.logging.analytics.AnalyticsConfig
import pm.bam.gamedeals.logging.di.loggingAndroidModule
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.logging.featureflags.NoOpFeatureFlags
import pm.bam.gamedeals.remote.di.remoteModule
import pm.bam.gamedeals.remote.gamerpower.di.gamerpowerNetworkModule
import pm.bam.gamedeals.remote.gamerpower.di.gamerpowerRemoteModule
import pm.bam.gamedeals.remote.igdb.auth.IgdbCredentials
import pm.bam.gamedeals.remote.igdb.di.igdbNetworkModule
import pm.bam.gamedeals.remote.igdb.di.igdbRemoteModule
import pm.bam.gamedeals.remote.itad.auth.ItadCredentials
import pm.bam.gamedeals.remote.itad.di.itadAndroidModule
import pm.bam.gamedeals.remote.itad.di.itadNetworkModule
import pm.bam.gamedeals.remote.itad.di.itadRemoteModule
import pm.bam.gamedeals.remote.logic.RemoteBuildType

/**
 * Application class swapped in by [KoinTestRunner] for instrumented tests. Loads the
 * production Koin modules and then layers `test*OverridesModule` on top; Koin's
 * last-load-wins semantics let those overrides redefine the network clients, the
 * DomainDatabase, the settings and sign-in stores and the image loader without touching production code. Keep the module
 * list in step with GameDealsApplication, or MainActivity can't open every screen.
 */
class TestGameDealsApplication : Application() {

    override fun onCreate() {
        super.onCreate()
        startTestKoin()
        // The production startup work, so journeys see sign-in arm the notification poll, sync the lists and redraw the
        // widgets as the real app does. Once per process: it keeps running if a library module's tests restart Koin.
        AppLifecycles(this, CoroutineScope(SupervisorJob() + Dispatchers.IO), GlobalContext.get().get<Logger>()).start()
    }

    /** Starts the app's Koin. Also called again by [ModuleKoinListener] after a library module's tests stopped it. */
    fun startTestKoin() {
        startKoin {
            androidContext(this@TestGameDealsApplication)
            modules(
                loggingAndroidModule,
                commonModule,
                commonAndroidModule,
                commonUiModule,
                domainModule,
                domainAndroidModule,
                // The gamedeals.bam.pm Worker (sale dates, game signals, switches) at a host that never resolves, so no
                // device test reads live data or spends the production Worker's quota.
                remoteModule(RemoteBuildType.RELEASE, winterSaleEventBaseUrl = "https://gamedeals-site.invalid"),
                // Every network client (ITAD, IGDB, GamerPower) is replaced by testNetworkOverridesModule,
                // so no test reaches a real server.
                itadNetworkModule,
                itadRemoteModule,
                itadAndroidModule,
                module { single { ItadCredentials(apiKey = "test-key") } },
                igdbNetworkModule,
                igdbRemoteModule,
                module { single { IgdbCredentials(clientId = "test-client", clientSecret = "test-secret") } },
                gamerpowerNetworkModule,
                gamerpowerRemoteModule,
                module {
                    single { AnalyticsConfig(environment = "test", appVersion = BuildConfig.VERSION_NAME) }
                    single { AppInfo(versionName = BuildConfig.VERSION_NAME, versionCode = BuildConfig.VERSION_CODE.toLong(), storeId = packageName, isDebug = true) }
                },
                // The same feature modules as the production app, so MainActivity can open any screen.
                appModule,
                homeModule,
                gameModule,
                giveawaysModule,
                storeModule,
                bundlesModule,
                accountModule,
                dealsModule,
                discoverModule,
                onboardingModule,
                appUpdateModule,
                // Every switch at its default, without reading the Worker's switch file.
                module { single<FeatureFlags> { NoOpFeatureFlags } },
                testNetworkOverridesModule,
                // The Winter Sale's sources, hidden unless a test turns the sale on (TestWinterSale).
                module {
                    single<WinterSaleEventRepository> { TestWinterSale }
                    single<WinterSaleReminder> { QuietReminder }
                    single<WinterSaleHubSource> { FakeItadSale }
                },
                testDatabaseOverridesModule,
                testStorageOverridesModule,
                testImageLoaderOverridesModule,
            )
        }
    }
}
