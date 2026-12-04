package pm.bam.gamedeals.iosApp

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.ComposeUIViewController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.ktor3.KtorNetworkFetcherFactory
import coil3.request.crossfade
import io.sentry.kotlin.multiplatform.Sentry
import io.sentry.kotlin.multiplatform.protocol.User
import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.Platform
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.core.context.startKoin
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.timeIntervalSince1970
import platform.UIKit.UIViewController
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.UIKit.UIApplication
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityExtraLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityLarge
import platform.UIKit.UIContentSizeCategoryAccessibilityMedium
import platform.UIKit.UIContentSizeCategoryDidChangeNotification
import platform.UIKit.UIContentSizeCategoryExtraExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryExtraExtraLarge
import platform.UIKit.UIContentSizeCategoryExtraLarge
import platform.UIKit.UIContentSizeCategoryExtraSmall
import platform.UIKit.UIContentSizeCategoryMedium
import platform.UIKit.UIContentSizeCategorySmall
import pm.bam.gamedeals.common.ui.layout.IosTextSize
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.layout.LocalAppTextScale
import pm.bam.gamedeals.common.di.commonIosModule
import pm.bam.gamedeals.common.di.commonModule
import pm.bam.gamedeals.common.imaging.appCoilLogger
import pm.bam.gamedeals.common.navigation.Destination
import pm.bam.gamedeals.common.navigation.NotificationRoute
import pm.bam.gamedeals.common.navigation.NotificationRouteBus
import pm.bam.gamedeals.domain.repositories.wintersale.WinterSaleEventRepository
import pm.bam.gamedeals.domain.repositories.wintersale.isAvailable
import pm.bam.gamedeals.common.navigation.SearchController
import pm.bam.gamedeals.common.navigation.SignInPromptController
import pm.bam.gamedeals.common.ui.shell.RefreshFeatureSwitchesOnStart
import pm.bam.gamedeals.common.ui.di.commonUiModule
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.common.version.AppInfo
import org.koin.compose.koinInject
import pm.bam.gamedeals.common.ui.platform.LocalPlatformActions
import pm.bam.gamedeals.common.ui.signals.LocalGameSignals
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.ProvideDeviceFeature
import pm.bam.gamedeals.common.ui.platform.rememberPlatformActions
import pm.bam.gamedeals.common.ui.shell.GameDealsAppShell
import pm.bam.gamedeals.common.ui.shell.TopLevelDestination
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.di.domainIosModule
import pm.bam.gamedeals.domain.di.domainModule
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.ThemeMode
import pm.bam.gamedeals.domain.repositories.notifications.NotificationsRepository
import pm.bam.gamedeals.domain.repositories.settings.SettingsRepository
import pm.bam.gamedeals.domain.scheduling.followLibrarySessions
import pm.bam.gamedeals.domain.scheduling.applyNotificationLifecycle
import pm.bam.gamedeals.feature.account.di.accountModule
import pm.bam.gamedeals.feature.account.navigation.accountScreen
import pm.bam.gamedeals.feature.account.ui.SignInPromptHost
import pm.bam.gamedeals.feature.appupdate.di.appUpdateModule
import pm.bam.gamedeals.feature.appupdate.ui.AppUpdateHost
import pm.bam.gamedeals.feature.account.ui.rememberNotificationBellState
import pm.bam.gamedeals.feature.bundles.di.bundlesModule
import pm.bam.gamedeals.feature.bundles.navigation.bundleDetailScreen
import pm.bam.gamedeals.feature.bundles.navigation.bundlesScreen
import pm.bam.gamedeals.feature.deals.di.dealsModule
import pm.bam.gamedeals.feature.deals.navigation.dealsScreen
import pm.bam.gamedeals.feature.debug.navigation.debugScreen
import pm.bam.gamedeals.feature.discover.di.discoverModule
import pm.bam.gamedeals.feature.discover.navigation.discoverResultsScreen
import pm.bam.gamedeals.feature.discover.navigation.discoverScreen
import pm.bam.gamedeals.feature.game.di.gameModule
import pm.bam.gamedeals.feature.game.navigation.gamePageScreen
import pm.bam.gamedeals.feature.giveaways.di.giveawaysModule
import pm.bam.gamedeals.feature.giveaways.navigation.giveawaysScreen
import pm.bam.gamedeals.feature.home.di.homeModule
import pm.bam.gamedeals.feature.home.navigation.homeScreen
import pm.bam.gamedeals.feature.home.navigation.winterSaleGuideScreen
import pm.bam.gamedeals.feature.home.navigation.yearInDealsScreen
import pm.bam.gamedeals.feature.home.navigation.dealSwipeScreen
import pm.bam.gamedeals.feature.onboarding.di.onboardingModule
import pm.bam.gamedeals.feature.onboarding.navigation.onboardingScreen
import pm.bam.gamedeals.feature.store.di.storeModule
import pm.bam.gamedeals.feature.store.navigation.storeScreen
import pm.bam.gamedeals.feature.webview.navigation.webViewScreen
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.logging.featureflags.reportSwitchesToSentry
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.AnalyticsConfig
import pm.bam.gamedeals.logging.configureSentryOptions
import pm.bam.gamedeals.logging.di.loggingIosModule
import pm.bam.gamedeals.logging.error
import pm.bam.gamedeals.remote.di.remoteModule
import pm.bam.gamedeals.remote.gamerpower.di.gamerpowerNetworkModule
import pm.bam.gamedeals.remote.gamerpower.di.gamerpowerRemoteModule
import pm.bam.gamedeals.remote.igdb.auth.IgdbCredentials
import pm.bam.gamedeals.remote.igdb.di.igdbNetworkModule
import pm.bam.gamedeals.remote.igdb.di.igdbRemoteModule
import pm.bam.gamedeals.remote.itad.auth.ItadCredentials
import pm.bam.gamedeals.remote.itad.di.itadIosModule
import pm.bam.gamedeals.remote.itad.di.itadNetworkModule
import pm.bam.gamedeals.remote.itad.di.itadRemoteModule
import pm.bam.gamedeals.remote.logic.RemoteBuildType

@Suppress("FunctionName", "unused")
fun MainViewController(): UIViewController {
    bootstrapKoin()
    return ComposeUIViewController { App() }
}

/** Swift-facing: start Koin early (idempotent) so a background launch has a graph before the Compose UI exists. */
fun startKoinIfNeeded() = bootstrapKoin()

/**
 * Swift-facing: arm Sentry's crash/perf handlers. Call first in `AppDelegate.didFinishLaunching`, before Koin,
 * so a startup crash is still captured. Release/dist come from the bundle; the shared policy lives in
 * [configureSentryOptions].
 *
 * Gated to release builds with a provisioned DSN, mirroring Android's `initSentry()`: debug binaries early-return
 * (zero cost, and our own dev/test runs never pollute the production dashboard), as does a build with no DSN
 * (local/dev without `Secrets.xcconfig`).
 *
 * Not named `initSentry`: Kotlin/Native mangles any `init*` top-level function to `doInit*` in the ObjC/Swift API.
 */
@OptIn(ExperimentalNativeApi::class)
fun startSentry() {
    if (Platform.isDebugBinary) return
    val dsn = infoPlistString("SentryDsn")
    if (dsn.isEmpty()) return
    val shortVersion = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "0"
    val build = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleVersion") as? String ?: "0"
    Sentry.init { options ->
        configureSentryOptions(
            options = options,
            dsn = dsn,
            release = "pm.bam.gamedeals@$shortVersion+$build",
            dist = build,
            tracesSampleRate = SENTRY_TRACES_SAMPLE_RATE,
        )
    }
}

/** Swift-facing: a tapped notification's `userInfo[route]` → the shared bus the nav host collects. */
fun deliverNotificationRoute(routeKey: String?) {
    NotificationRoute.fromKey(routeKey)?.let { NotificationRouteBus.deliver(it) }
}

/**
 * Swift-facing: the waitlist alert's "Mark as read" action. iOS may run this with the app in the background, so
 * [onDone] always runs — the app delegate hands it the notification completion handler, which lets iOS suspend
 * the app again. A failure is logged and dropped: the alerts simply stay unread in the app.
 */
fun markAllNotificationsRead(onDone: () -> Unit) {
    notificationLifecycleScope.launch {
        val koin = KoinPlatform.getKoin()
        try {
            koin.get<NotificationsRepository>().markAllRead()
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { error(koin.get<Logger>(), t) { "Mark-all-read from a notification action failed." } }
        } finally {
            onDone()
        }
    }
}

// Transaction sampling for performance tracing — mirrors Android; dial to ~0.2 once production volume is known.
private const val SENTRY_TRACES_SAMPLE_RATE = 1.0

private var koinStarted = false
private var notificationLifecycleStarted = false
private val notificationLifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private var libraryLifecycleStarted = false
private val libraryLifecycleScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
private val sentryUserScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

@OptIn(ExperimentalNativeApi::class)
private fun bootstrapKoin() {
    if (koinStarted) return
    koinStarted = true
    val iosAppModule = module {
        single<Clock> { Clock { (NSDate().timeIntervalSince1970 * 1000.0).toLong() } }
        single<ImageLoader> {
            ImageLoader.Builder(PlatformContext.INSTANCE)
                .crossfade(true)
                .logger(appCoilLogger(get(), debug = Platform.isDebugBinary))
                .components { add(KtorNetworkFetcherFactory()) }
                .build()
        }
        // IGDB creds come from Info.plist keys IGDBClientId / IGDBClientSecret
        single { IgdbCredentials(infoPlistString("IGDBClientId"), infoPlistString("IGDBClientSecret")) }
        // ITAD key comes from Info.plist key ITADApiKey (Secrets.xcconfig: ITAD_API_KEY).
        // OAuth client id from ITADOAuthClientId (Secrets.xcconfig: ITAD_OAUTH_CLIENT_ID).
        single { ItadCredentials(infoPlistString("ITADApiKey"), infoPlistString("ITADOAuthClientId")) }
        // Analytics base properties (env tag + version) for an Analytics provider to stamp on every event;
        // unused while loggingIosModule binds NoOpAnalytics.
        single {
            AnalyticsConfig(
                environment = analyticsEnvironment(),
                appVersion = NSBundle.mainBundle.objectForInfoDictionaryKey("CFBundleShortVersionString") as? String ?: "0",
            )
        }
        // Build identity for the minimum-version gate. Mirrors the Android registration in
        // GameDealsApplication; deliberately separate from AnalyticsConfig so a gating decision never reads
        // out of the analytics namespace.
        //
        // AppStoreId (Info.plist) is the app's numeric App Store id, used by the Update button to open the store listing.
        single {
            AppInfo(
                versionName = infoPlistString("CFBundleShortVersionString").ifEmpty { "0" },
                versionCode = infoPlistString("CFBundleVersion").toLongOrNull() ?: 0L,
                storeId = infoPlistString("AppStoreId"),
                isDebug = Platform.isDebugBinary,
            )
        }
    }

    startKoin {
        modules(
            loggingIosModule,
            commonModule,
            commonIosModule,
            commonUiModule,
            domainModule,
            domainIosModule,
            remoteModule(currentRemoteBuildType()),
            gamerpowerNetworkModule,
            gamerpowerRemoteModule,
            igdbNetworkModule,
            igdbRemoteModule,
            // ITAD is the live DealsSource.
            itadNetworkModule,
            itadRemoteModule,
            itadIosModule,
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
            iosAppModule,
        )
    }

    SingletonImageLoader.setSafe { _ ->
        org.koin.mp.KoinPlatform.getKoin().get()
    }

    attachSentryUser()
    startFeatureSwitches()
    startNotificationLifecycle()
    startLibraryLifecycle()
}

/**
 * Attaches the anonymised, stable install id as the Sentry user so issues group by "users affected" without any
 * PII — mirrors Android's `attachSentryUser`. The id comes from [SettingsRepository] (needs Koin), hence this runs
 * after `startKoin`; the crash handler is already armed from [startSentry]. No-op when Sentry is disabled (no DSN).
 */
private fun attachSentryUser() {
    if (!Sentry.isEnabled()) return
    sentryUserScope.launch {
        try {
            val installId = KoinPlatform.getKoin().get<SettingsRepository>().getInstallId()
            Sentry.setUser(User().apply { id = installId })
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { error(KoinPlatform.getKoin().get<Logger>(), t) { "Failed to attach Sentry user." } }
        }
    }
}

/**
 * Mirrors Android's `GameDealsApplication.startFeatureSwitches`: load the remote feature switches at launch (the saved
 * copy, then the switch file unless fetched in the last 15 minutes) and keep Sentry reports stamped with their values.
 */
private fun startFeatureSwitches() {
    sentryUserScope.launch {
        try {
            val featureFlags = KoinPlatform.getKoin().get<FeatureFlags>()
            featureFlags.refresh()
            reportSwitchesToSentry(featureFlags)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            runCatching { error(KoinPlatform.getKoin().get<Logger>(), t) { "Feature switches couldn't be started." } }
        }
    }
}

/** "debug"/"release" for the analytics environment tag — mirrors Android's isDebuggable() split. */
@OptIn(ExperimentalNativeApi::class)
private fun analyticsEnvironment(): String = if (Platform.isDebugBinary) "debug" else "release"

/**
 * Mirrors Android's `GameDealsApplication.runNotificationLifecycle`: reconcile the background poll with auth +
 * opt-in on every launch (incl. a background launch) and clear the surfaced-id set on logout. The auth StateFlow
 * emits the current state immediately, so this also re-arms a dropped BGAppRefresh chain after a reboot/force-quit.
 */
private fun startNotificationLifecycle() {
    if (notificationLifecycleStarted) return
    notificationLifecycleStarted = true
    val koin = KoinPlatform.getKoin()
    notificationLifecycleScope.launch {
        koin.get<AuthTokenStore>().observeAuthState().collect { state ->
            try {
                applyNotificationLifecycle(state, koin.get(), koin.get(), koin.get(), koin.get())
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                runCatching { error(koin.get<Logger>(), t) { "Notification lifecycle update failed." } }
            }
        }
    }
}

/**
 * Mirrors Android's `GameDealsApplication.runLibraryLifecycle`: reconcile the user's ITAD library (waitlist /
 * collection / ignored) into Room on login — regardless of which entry point signed the user in or which tab is
 * alive — and wipe it on logout. It follows the sign-in's id ([followLibrarySessions]), so it also syncs on launch,
 * a username backfill doesn't reconcile again, and one account replacing another is never missed.
 */
private fun startLibraryLifecycle() {
    if (libraryLifecycleStarted) return
    libraryLifecycleStarted = true
    val koin = KoinPlatform.getKoin()
    libraryLifecycleScope.launch {
        followLibrarySessions(koin.get(), koin.get(), koin.get(), koin.get(), koin.get(), koin.get())
    }
}

@Composable
private fun App() {
    val settings = remember { KoinPlatform.getKoin().get<SettingsRepository>() }
    // Theme preference (#193): follow the stored choice, defaulting to SYSTEM until the Storage read lands.
    val themeMode by settings.observeThemeMode().collectAsState(initial = ThemeMode.SYSTEM)
    val darkTheme = when (themeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    GameDealsTheme(darkTheme = darkTheme) {
        ProvideIosTextSize {
        CompositionLocalProvider(
            LocalPlatformActions provides rememberPlatformActions(),
            LocalGameSignals provides koinInject(),
            LocalDeviceRatings provides koinInject(),
        ) {
            // First launch shows the onboarding carousel; thereafter Home. `null` while the (fast) Storage read
            // is in flight — render nothing rather than flashing Home and bouncing into onboarding.
            val startDestination by produceState<Destination?>(initialValue = null) {
                value = if (settings.getOnboardingCompleted()) Destination.Home else Destination.Onboarding
            }
            ProvideDeviceFeature { startDestination?.let { AppNavHost(startDestination = it) } }

            // Minimum-version gate. A sibling of the nav host rather than a child, so it covers every route —
            // onboarding included — and shows even while startDestination is still resolving. Mirrors MainActivity.
            AppUpdateHost()
            RefreshFeatureSwitchesOnStart()
        }
        }
    }
}

/**
 * Large text: shows the app's text at iPhone's own sizes (see [IosTextSize]), and follows a change to the setting
 * while the app is open. The framework's default grew text only about 1.5 times at AX2, and only after a relaunch.
 */
@Composable
private fun ProvideIosTextSize(content: @Composable () -> Unit) {
    var category by remember { mutableStateOf(UIApplication.sharedApplication.preferredContentSizeCategory) }
    DisposableEffect(Unit) {
        val observer = NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIContentSizeCategoryDidChangeNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ -> category = UIApplication.sharedApplication.preferredContentSizeCategory }
        onDispose { NSNotificationCenter.defaultCenter.removeObserver(observer) }
    }
    val scale = iosTextSizeOf(category).fontScale
    // Sheets, dialogs and menus open in a layer of their own that takes the system's scale back; they re-apply this.
    CompositionLocalProvider(LocalAppTextScale provides scale) { ProvideTextScale(scale, content) }
}

private fun iosTextSizeOf(category: String?): IosTextSize = when (category) {
    UIContentSizeCategoryExtraSmall -> IosTextSize.ExtraSmall
    UIContentSizeCategorySmall -> IosTextSize.Small
    UIContentSizeCategoryMedium -> IosTextSize.Medium
    UIContentSizeCategoryExtraLarge -> IosTextSize.ExtraLarge
    UIContentSizeCategoryExtraExtraLarge -> IosTextSize.ExtraExtraLarge
    UIContentSizeCategoryExtraExtraExtraLarge -> IosTextSize.ExtraExtraExtraLarge
    UIContentSizeCategoryAccessibilityMedium -> IosTextSize.AccessibilityMedium
    UIContentSizeCategoryAccessibilityLarge -> IosTextSize.AccessibilityLarge
    UIContentSizeCategoryAccessibilityExtraLarge -> IosTextSize.AccessibilityExtraLarge
    UIContentSizeCategoryAccessibilityExtraExtraLarge -> IosTextSize.AccessibilityExtraExtraLarge
    UIContentSizeCategoryAccessibilityExtraExtraExtraLarge -> IosTextSize.AccessibilityExtraExtraExtraLarge
    else -> IosTextSize.Large
}

@Composable
private fun AppNavHost(startDestination: Destination) {
    val navController = rememberNavController()
    // External / website links open in SFSafariViewController rather than the standalone Safari app, so the user
    // stays in-context — mirrors the Android NavGraph's Custom Tab routing.
    val platformActions = LocalPlatformActions.current

    // Top-level (bottom-nav tab) navigation: pop to Home saving state, single-top, restore — mirrors the Android
    // `NavigationActions.navigateTopLevel`. Home, not the graph's start destination, which is Onboarding on first run.
    fun navigateTopLevel(destination: Destination) {
        navController.navigate(destination) {
            popUpTo(Destination.Home) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // Route taps on background (OS-tray) notifications into the nav graph — mirrors the Android NavGraph.
    // The bus is consume-once, so this won't re-navigate.
    val winterSaleEvents = remember { KoinPlatform.getKoin().get<WinterSaleEventRepository>() }
    LaunchedEffect(Unit) {
        NotificationRouteBus.routes.collect { route ->
            when (route) {
                NotificationRoute.Notifications -> navController.navigate(Destination.Notifications)
                NotificationRoute.FollowedSeries -> navController.navigate(Destination.FollowedSeriesList)
                // iOS can't re-check the event when the reminder fires, so a remote disable is honoured here instead.
                NotificationRoute.WinterSaleGuide ->
                    if (winterSaleEvents.isAvailable()) {
                        navController.navigate(Destination.WinterSaleGuide)
                    } else {
                        navController.navigate(Destination.Home) { popUpTo(Destination.Home); launchSingleTop = true }
                    }
                NotificationRoute.Bundles -> navController.navigate(Destination.Bundles)
                NotificationRoute.Giveaways -> navigateTopLevel(Destination.Giveaways)
            }
        }
    }

    // Siri / Shortcuts / Spotlight actions (AppShortcuts.swift) and widget links. Consume-once, like the notification bus above.
    LaunchedEffect(Unit) {
        AppShortcutBus.requests.collect { shortcut ->
            when (shortcut) {
                AppShortcut.Giveaways -> navigateTopLevel(Destination.Giveaways)
                is AppShortcut.Game -> navController.navigate(Destination.Game(shortcut.gameId))
                is AppShortcut.SharedWishlist -> navController.navigate(Destination.SharedWishlist(shortcut.gameIds.joinToString(",")))
                AppShortcut.Waitlist -> {
                    navController.navigate(Destination.WaitlistList)
                    // Signed out, the waitlist is empty — offer sign-in on top of it rather than show a blank list.
                    val authState = KoinPlatform.getKoin().get<AuthTokenStore>().observeAuthState().first()
                    if (authState !is AuthState.LoggedIn) SignInPromptController.requestWhenReady()
                }
                is AppShortcut.SearchDeals -> {
                    navigateTopLevel(Destination.Deals)
                    if (shortcut.query.isNotEmpty()) SearchController.search(shortcut.query)
                }
            }
        }
    }

    val currentDestination by navController.currentBackStackEntryAsState()
    val selectedTab = TopLevelDestination.entries.firstOrNull { tab ->
        currentDestination?.destination?.hierarchy?.any { it.hasRoute(tab.destination::class) } == true
    }
    val isTab = selectedTab != null

    // The shared toolbar's search field reflects the active query (null = browse mode), kept in sync via
    // SearchController so a search started anywhere (toolbar submit or a deep-link) is shown there.
    val activeSearchQuery by SearchController.activeQuery.collectAsState()

    // Toolbar notification bell: shown only while logged in (a logged-out user has no notifications),
    // badged with the unread tally. Same destination as the Account hub's Notifications row.
    val notificationBell = rememberNotificationBellState()

    GameDealsAppShell(
        selectedTab = selectedTab,
        showTopBar = isTab,
        showBottomBar = isTab,
        onSelectTab = { navigateTopLevel(it.destination) },
        activeSearchQuery = activeSearchQuery,
        onSearchSubmit = { query ->
            navigateTopLevel(Destination.Deals)
            SearchController.search(query)
        },
        onSearchClosed = { SearchController.clear() },
        onBrowseStores = null,
        showNotifications = notificationBell.visible,
        notificationUnreadCount = notificationBell.unreadCount,
        onOpenNotifications = { navController.navigate(Destination.Notifications) },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = startDestination,
            modifier = Modifier.padding(padding),
        ) {
        homeScreen(
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
            goToGameByTitle = { title -> navController.navigate(Destination.GameDetailsByTitle(title)) },
            goToWaitlist = { navController.navigate(Destination.WaitlistList) },
            goToCollection = { navController.navigate(Destination.CollectionList) },
            goToWeb = { url, _ -> platformActions.openInApp(url) },
            goToBundles = { navController.navigate(Destination.Bundles) },
            goToBundle = { bundleId -> navController.navigate(Destination.BundleDetail(bundleId)) },
            goToWinterSale = { navController.navigate(Destination.WinterSaleGuide) },
            goToYearInDeals = { navController.navigate(Destination.YearInDeals) },
            goToDealSwipe = { navController.navigate(Destination.DealSwipe) },
        )
        yearInDealsScreen(onBack = { navController.popBackStack() })
        dealSwipeScreen(
            onBack = { navController.popBackStack() },
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
        )
        winterSaleGuideScreen(
            onBack = { navController.popBackStack() },
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
            goToOffer = { url -> platformActions.openInApp(url) },
            goToForYou = { navController.navigate(Destination.WinterSaleForYou) },
            goToSaleList = { shelf, saleEnd -> navController.navigate(Destination.WinterSaleList(shelf, saleEnd)) },
        )
        dealsScreen(
            goToWeb = { url, _ -> platformActions.openInApp(url) },
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
            goToDiscover = { navController.navigate(Destination.Discover) },
        )
        discoverScreen(
            navController = navController,
            goToResults = { filter ->
                navController.navigate(
                    Destination.DiscoverResults(
                        genreIds = filter.genreIds.joinToString(","),
                        themeIds = filter.themeIds.joinToString(","),
                        gameModeIds = filter.gameModeIds.joinToString(","),
                        perspectiveIds = filter.perspectiveIds.joinToString(","),
                        keywordIds = filter.keywordIds.joinToString(","),
                    )
                )
            },
        )
        discoverResultsScreen(
            navController = navController,
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
            goToWeb = { url -> platformActions.openInApp(url) },
        )
        accountScreen(
            navController = navController,
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
            goToWeb = { url -> platformActions.openInApp(url) },
            onReplayOnboarding = { navController.navigate(Destination.Onboarding) },
        )
        // Developer tools — mirrors the Android NavGraph. Entry point is debug-gated in the Account hub.
        debugScreen(navController = navController)
        onboardingScreen(
            // Replay pops back to where it was launched from; first run (nothing behind it) opens Home and
            // drops Onboarding so a back press exits the app — mirrors Android's NavigationActions.finishOnboarding.
            onFinish = {
                if (!navController.popBackStack()) {
                    navController.navigate(Destination.Home) {
                        popUpTo(Destination.Onboarding) { inclusive = true }
                    }
                }
            },
        )
        gamePageScreen(
            navController = navController,
            goToWeb = { url, _ -> platformActions.openInApp(url) },
            goToBundle = { bundleId -> navController.navigate(Destination.BundleDetail(bundleId)) },
            goToSearchByTitle = { title ->
                navigateTopLevel(Destination.Deals)
                SearchController.search(title)
            },
        )
        giveawaysScreen(
            goToWeb = { url, _ -> platformActions.openInApp(url) },
        )
        bundlesScreen(
            navController = navController,
            goToBundle = { bundleId -> navController.navigate(Destination.BundleDetail(bundleId)) },
        )
        bundleDetailScreen(
            navController = navController,
            goToWeb = { url, _ -> platformActions.openInApp(url) },
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
        )
        storeScreen(
            navController = navController,
            goToWeb = { url, _ -> platformActions.openInApp(url) },
            goToGame = { gameId -> navController.navigate(Destination.Game(gameId)) },
        )
        webViewScreen(
            onBack = { navController.popBackStack() },
        )
        }

        // One shell-level sign-in sheet for every gated action (waitlist/collection/ignore/note), driven by
        // SignInPromptController — mirrors the Android NavGraph.
        SignInPromptHost()
    }
}

@OptIn(ExperimentalNativeApi::class)
private fun currentRemoteBuildType(): RemoteBuildType =
    if (Platform.isDebugBinary) RemoteBuildType.DEBUG else RemoteBuildType.RELEASE

private fun infoPlistString(key: String): String =
    (NSBundle.mainBundle.objectForInfoDictionaryKey(key) as? String).orEmpty()
