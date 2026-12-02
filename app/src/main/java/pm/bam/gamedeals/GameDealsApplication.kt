package pm.bam.gamedeals

import android.app.Application
import android.content.pm.ApplicationInfo
import android.os.StrictMode
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.protocol.User
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.android.inject
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin
import org.koin.dsl.module
import pm.bam.gamedeals.common.di.commonAndroidModule
import pm.bam.gamedeals.common.di.commonModule
import pm.bam.gamedeals.common.version.AppInfo
import pm.bam.gamedeals.common.ui.di.commonUiModule
import pm.bam.gamedeals.di.appModule
import pm.bam.gamedeals.domain.di.domainAndroidModule
import pm.bam.gamedeals.domain.di.domainModule
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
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
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.AnalyticsConfig
import pm.bam.gamedeals.logging.configureSentryOptions
import pm.bam.gamedeals.logging.di.loggingAndroidModule
import pm.bam.gamedeals.logging.error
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

class GameDealsApplication : Application(), SingletonImageLoader.Factory {

    private val imageLoader: ImageLoader by inject()
    private val logger: Logger by inject()

    /**
     * Application-scoped fire-and-forget work: DB warm-up, cache maintenance, the
     * auth-driven lifecycles, and attaching the Sentry user once Koin is up.
     *
     * Backed by a [SupervisorJob] so one failed child doesn't tear down siblings,
     * and pinned to [Dispatchers.IO] since the typical use case is I/O-bound
     * warm-up. Not cancelled manually — the [Application] lives for the entire
     * process lifetime, so the scope dies with the process.
     */
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        initSentry()
        startKoin {
            androidContext(this@GameDealsApplication)
            modules(
                loggingAndroidModule,
                commonModule,
                commonAndroidModule,
                commonUiModule,
                domainModule,
                domainAndroidModule,
                remoteModule(currentRemoteBuildType(), BuildConfig.WINTER_SALE_EVENT_BASE_URL),
                gamerpowerNetworkModule,
                gamerpowerRemoteModule,
                igdbNetworkModule,
                igdbRemoteModule,
                module { single { IgdbCredentials(BuildConfig.IGDB_CLIENT_ID, BuildConfig.IGDB_CLIENT_SECRET) } },
                // ITAD is the live DealsSource.
                itadNetworkModule,
                itadRemoteModule,
                itadAndroidModule,
                module { single { ItadCredentials(BuildConfig.ITAD_API_KEY, BuildConfig.ITAD_OAUTH_CLIENT_ID) } },
                // Analytics base properties (env tag + version) for an Analytics provider to stamp on every event.
                // Provided here from BuildConfig like the creds above; unused while :logging binds NoOpAnalytics.
                module {
                    single {
                        AnalyticsConfig(
                            environment = if (isDebuggable()) "debug" else "release",
                            appVersion = BuildConfig.VERSION_NAME,
                        )
                    }
                    // Build identity for the minimum-version gate. Kept separate from AnalyticsConfig above
                    // (which carries the same version string) so a gating decision never reads out of the
                    // analytics namespace. storeId is the Play package name.
                    single {
                        AppInfo(
                            versionName = BuildConfig.VERSION_NAME,
                            versionCode = BuildConfig.VERSION_CODE.toLong(),
                            storeId = packageName,
                            isDebug = isDebuggable(),
                        )
                    }
                },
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
            )
        }
        attachSentryUser()
        AppLifecycles(this, applicationScope, logger).start()
        if (isDebuggable()) {
            StrictMode.setThreadPolicy(
                StrictMode.ThreadPolicy.Builder()
                    .detectAll()
                    .penaltyLog()
                    .build()
            )
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader = imageLoader

    private fun isDebuggable(): Boolean =
        (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    /**
     * Initialise the Sentry SDK as the very first thing in [onCreate], synchronously, so the crash and
     * ANR handlers are armed before any other startup work can throw. `sentry-android` init is only a few
     * milliseconds, so the cold-start cost is negligible and worth paying for startup-crash coverage.
     *
     * Gated to release builds with a configured DSN: debuggable builds early-return (zero cost, and our
     * own dev/test runs never pollute the production dashboard). The R8 mapping that de-obfuscates these
     * traces is uploaded by the Sentry Gradle plugin — see app/build.gradle.kts.
     */
    private fun initSentry() {
        if (isDebuggable() || BuildConfig.SENTRY_DSN.isEmpty()) return
        Sentry.init { options ->
            // Shared policy (env, sampling, PII, breadcrumb scrubbing) lives in :logging so Android and iOS
            // stay in lockstep; only the platform-sourced dsn/release/dist differ.
            configureSentryOptions(
                options = options,
                dsn = BuildConfig.SENTRY_DSN,
                release = "pm.bam.gamedeals@${BuildConfig.VERSION_NAME}+${BuildConfig.VERSION_CODE}",
                dist = BuildConfig.VERSION_CODE.toString(),
                tracesSampleRate = TRACES_SAMPLE_RATE,
            )
        }
    }

    /**
     * Attaches an anonymised, stable install id as the Sentry user so issues can be grouped by
     * "users affected" without shipping any PII. The id comes from [SettingsRepository] (so it needs
     * Koin), hence this runs after [startKoin]; the crash handler is already armed from [initSentry], so
     * a crash in the gap is still captured, just without the id. No-op when Sentry is disabled (debug /
     * no DSN). Fire-and-forget on [applicationScope]; failures are logged but never crash the app.
     */
    private fun attachSentryUser() {
        if (!Sentry.isEnabled()) return
        applicationScope.launch {
            try {
                val installId = get<SettingsRepository>().getInstallId()
                Sentry.setUser(User().apply { id = installId })
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                try {
                    error(logger, throwable = t) { "Failed to attach Sentry user" }
                } catch (_: Throwable) {
                }
            }
        }
    }

    private companion object {
        /**
         * Transaction sampling for performance tracing. Start at 1.0 to confirm transactions flow, then
         * lower (~0.2) once production volume is understood.
         */
        const val TRACES_SAMPLE_RATE = 1.0
    }
}

private fun currentRemoteBuildType(): RemoteBuildType = when (BuildConfig.BUILD_TYPE) {
    "release" -> RemoteBuildType.RELEASE
    else -> RemoteBuildType.DEBUG
}
