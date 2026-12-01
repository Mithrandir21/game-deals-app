package pm.bam.gamedeals

import android.content.Context
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.db.DomainDatabase
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.repositories.cache.CacheMaintenance
import pm.bam.gamedeals.domain.repositories.giveaway.GiveawaysRepository
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.domain.scheduling.applyNotificationLifecycle
import pm.bam.gamedeals.domain.scheduling.followLibrarySessions
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.error
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.logging.featureflags.reportSwitchesToSentry
import pm.bam.gamedeals.widget.FreeGamesWidget
import pm.bam.gamedeals.widget.SaleCountdownWidget
import pm.bam.gamedeals.widget.WaitlistDealsWidget

/**
 * The app's long-running startup work, begun once Koin is up: feature switches, database warm-up, cache upkeep, and
 * the reactions to sign-in and settings (the notification poll, the library sync, widget redraws). Its own class so the
 * instrumented test app starts exactly the same wiring, and journey tests see sign-in arm the poll and sync the lists
 * as the real app does. Everything runs fire-and-forget on [applicationScope] and never fails the start.
 */
internal class AppLifecycles(
    private val context: Context,
    private val applicationScope: CoroutineScope,
    private val logger: Logger,
) : KoinComponent {

    fun start() {
        startFeatureSwitches()
        warmDomainDatabase()
        runCacheMaintenance()
        runNotificationLifecycle()
        runLibraryLifecycle()
        runWidgetUpdates()
    }

    /**
     * Loads the remote feature switches at app start (the saved copy first, then the switch file unless it was fetched
     * in the last 15 minutes), and keeps Sentry reports stamped with their values. Fire-and-forget on
     * [applicationScope], off the main thread (resolving the reader builds the Worker's HTTP client); it can't fail
     * the start.
     */
    private fun startFeatureSwitches() {
        applicationScope.launch {
            try {
                val featureFlags = get<FeatureFlags>()
                featureFlags.refresh()
                reportSwitchesToSentry(featureFlags)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                try {
                    error(logger, throwable = t) { "Feature switches couldn't be started" }
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Resolve [DomainDatabase] from Koin on a background thread. Without this, the
     * first DAO request — which happens during `HomeScreen`'s composition via
     * `koinViewModel()` — drives the singleton `RoomDatabase.Builder.build()` call
     * (and any pending destructive migrations) on the Main thread during the first
     * frame.
     *
     * `:app` doesn't have `androidx.room` on its compile classpath, so we can't dot
     * into `db.openHelper.writableDatabase` here. Resolving the singleton is enough
     * to force `.build()` — the actual SQLite connection then opens lazily on the
     * first DAO query, which already runs on a coroutine dispatcher.
     *
     * Fire-and-forget on a [SupervisorJob]-backed [Dispatchers.IO] scope: failures
     * here must never crash the app, since the regular DAO call path will surface
     * real errors with their proper context. [CancellationException] is rethrown so
     * structured concurrency stays honest if the scope is ever cancelled.
     */
    private fun warmDomainDatabase() {
        applicationScope.launch {
            try {
                get<DomainDatabase>()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                try {
                    error(logger, throwable = t) { "Failed to warm DomainDatabase" }
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Run startup cache maintenance (Phase 8) off the Main thread: the `cacheSchemaVersion` guard and the
     * eviction sweep over the ITAD caches. Fire-and-forget on the [applicationScope] (mirrors
     * [warmDomainDatabase]) — maintenance is best-effort and must never crash the app or block cold start;
     * [CancellationException] is rethrown so structured concurrency stays honest.
     */
    private fun runCacheMaintenance() {
        applicationScope.launch {
            try {
                get<CacheMaintenance>().runStartupMaintenance()
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                try {
                    error(logger, throwable = t) { "Cache maintenance failed" }
                } catch (_: Throwable) {
                }
            }
        }
    }

    /**
     * Keeps the background notification poll in sync with auth + the user's opt-in (background-notifications
     * feature, Phase D). Observing [AuthTokenStore.observeAuthState] re-arms the [NotificationScheduler] on
     * login when enabled (also covers app start / reboot since the StateFlow emits the current state), and on
     * logout cancels the poll and clears the surfaced-id set so a different account re-alerts cleanly. The
     * user's opt-in preference itself is preserved. Fire-and-forget on [applicationScope]; per-emission
     * failures are logged but never tear down the collector.
     */
    private fun runNotificationLifecycle() {
        applicationScope.launch {
            get<AuthTokenStore>().observeAuthState().collect { state ->
                try {
                    applyNotificationLifecycle(state, get(), get(), get(), get())
                } catch (ce: CancellationException) {
                    throw ce
                } catch (t: Throwable) {
                    try {
                        error(logger, throwable = t) { "Notification lifecycle update failed" }
                    } catch (_: Throwable) {
                    }
                }
            }
        }
    }

    /**
     * Keeps the user's ITAD library (waitlist / collection / ignored) in sync with auth, app-wide. Owning this
     * here — rather than in `AccountViewModel` — means the Room-backed id sets are reconciled on login no matter
     * which entry point signed the user in (the Account tab, the global sign-in sheet, or onboarding) or which
     * tab is on screen, and are wiped on logout. It follows the sign-in's id ([followLibrarySessions]), so app
     * start is covered, a username backfill doesn't reconcile again, and one account replacing another is never
     * missed. Fire-and-forget on [applicationScope]; failures are logged but never tear down the collector.
     */
    private fun runLibraryLifecycle() {
        applicationScope.launch {
            followLibrarySessions(get(), get(), get(), get(), get(), get())
        }
    }

    /**
     * Redraws the widgets when their data changes, so they don't wait for their 3-hour system refresh: the Waitlist
     * deals widget after the user signs in or out, waitlists a game, changes region, or its priced snapshot changes;
     * the Free Games widget whenever giveaways are fetched (e.g. the Giveaways tab refreshed them); the sale countdown
     * when its switch flips. The first emission is dropped (it is the state the widget already shows) and bursts are
     * debounced. A no-op when no widget is placed. A widget's own
     * refresh updates its data too, but the redraw then finds that data fresh, so this can't loop.
     */
    private fun runWidgetUpdates() {
        redrawOnChange(
            combine(
                get<AuthTokenStore>().observeAuthState().map { it is AuthState.LoggedIn },
                get<WaitlistRepository>().observeWaitlistIds(),
                get<WaitlistRepository>().observeWaitlistDisplay(),
                get<RegionRepository>().observeSelectedCountry().map { it.code },
            ) { loggedIn, ids, snapshot, region -> listOf(loggedIn, ids, snapshot, region) },
            name = "Waitlist deals",
        ) { WaitlistDealsWidget() }
        // Every fetch restamps all rows' expiry, so the oldest stamp changes exactly when giveaways are fetched.
        redrawOnChange(
            get<GiveawaysRepository>().observeGiveaways().map { list -> list.minOfOrNull { it.expires } },
            name = "Free Games",
        ) { FreeGamesWidget() }
        // The sale countdown widget becomes a plain tile, or comes back, when its remote switch flips.
        redrawOnChange(get<FeatureFlags>().observe(FeatureFlag.SaleCountdown), name = "Sale countdown") { SaleCountdownWidget() }
    }

    @OptIn(FlowPreview::class)
    private fun redrawOnChange(changes: Flow<Any?>, name: String, widget: () -> GlanceAppWidget) {
        applicationScope.launch {
            changes
                .distinctUntilChanged()
                .drop(1)
                .debounce(WIDGET_UPDATE_DEBOUNCE_MILLIS)
                .collect {
                    try {
                        widget().updateAll(context)
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        try {
                            error(logger, throwable = t) { "$name widget update failed" }
                        } catch (_: Throwable) {
                        }
                    }
                }
        }
    }

    private companion object {
        /** Collapses a burst of waitlist changes (e.g. a sign-in reconcile, then its priced snapshot) into one widget redraw. */
        const val WIDGET_UPDATE_DEBOUNCE_MILLIS = 2_000L
    }
}
