package pm.bam.gamedeals.domain.scheduling

import kotlinx.coroutines.CancellationException
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.repositories.account.AccountRepository
import pm.bam.gamedeals.domain.repositories.collection.CollectionRepository
import pm.bam.gamedeals.domain.repositories.ignored.IgnoredRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.logging.LogLevel
import pm.bam.gamedeals.logging.Logger

/**
 * Reconciles the user's ITAD library (waitlist / collection / ignored) with the current auth state, owned at
 * app scope rather than by any one screen. On [AuthState.LoggedIn] it runs the remote-as-truth reconcile so the
 * Room-backed id sets — which every badge, the Home stat cards, and the library lists read reactively — are
 * populated regardless of which login entry point was used (the Account tab, the global sign-in sheet, or
 * onboarding) or which tab is alive. On [AuthState.LoggedOut] it wipes those rows so a different account that
 * logs in next starts clean instead of briefly seeing the previous user's set. Login also backfills the ITAD
 * profile name when the stored session has none — a login whose `/user/info` call failed stays signed in but
 * nameless, and this is the retry that fixes it on the next launch. Each step is best-effort: a
 * failure is logged and the others still run. Shared so both platforms reconcile identically from their own
 * auth-state observer (mirrors [applyNotificationLifecycle]).
 */
suspend fun applyLibraryLifecycle(
    state: AuthState,
    waitlist: WaitlistRepository,
    collection: CollectionRepository,
    ignored: IgnoredRepository,
    account: AccountRepository,
    logger: Logger,
) = when (state) {
    is AuthState.LoggedIn -> {
        step(logger, "Waitlist sync failed") { waitlist.getWaitlist() }
        step(logger, "Collection sync failed") { collection.getCollection() }
        step(logger, "Ignored sync failed") { ignored.getIgnored() }
        step(logger, "Username backfill failed") { account.refreshUsernameIfMissing() }
    }
    AuthState.LoggedOut -> {
        step(logger, "Waitlist clear-local failed") { waitlist.clearLocal() }
        step(logger, "Collection clear-local failed") { collection.clearLocal() }
        step(logger, "Ignored clear-local failed") { ignored.clearLocal() }
    }
}

/**
 * One best-effort step: a failure is logged and the next step still runs. Cancellation (the account changed again, or
 * the app is closing) stops the rest instead of being logged as a failure of every remaining step.
 */
private suspend fun step(logger: Logger, failure: String, block: suspend () -> Any?) {
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        logger.log(LogLevel.ERROR, tag = "LibraryLifecycle", throwable = e) { failure }
    }
}
