package pm.bam.gamedeals.domain.scheduling

import dev.mokkery.MockMode
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.repositories.account.AccountRepository
import pm.bam.gamedeals.domain.repositories.collection.CollectionRepository
import pm.bam.gamedeals.domain.repositories.ignored.IgnoredRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.logging.Logger
import kotlin.test.Test
import kotlin.test.assertFailsWith

/** The shared, app-scoped library reconcile driven by each platform's auth-state observer. */
class LibraryLifecycleTest {

    private val waitlist: WaitlistRepository = mock(MockMode.autoUnit)
    private val collection: CollectionRepository = mock(MockMode.autoUnit)
    private val ignored: IgnoredRepository = mock(MockMode.autoUnit)
    private val account: AccountRepository = mock(MockMode.autoUnit)
    private val logger: Logger = mock(MockMode.autoUnit)

    @Test
    fun logged_in_reconciles_all_three_lists_and_clears_nothing() = runTest {
        everySuspend { waitlist.getWaitlist() } returns emptyList()
        everySuspend { collection.getCollection() } returns emptyList()
        everySuspend { ignored.getIgnored() } returns emptyList()

        applyLibraryLifecycle(AuthState.LoggedIn("bob"), waitlist, collection, ignored, account, logger)

        verifySuspend(exactly(1)) { waitlist.getWaitlist() }
        verifySuspend(exactly(1)) { collection.getCollection() }
        verifySuspend(exactly(1)) { ignored.getIgnored() }
        verifySuspend(exactly(0)) { waitlist.clearLocal() }
        verifySuspend(exactly(0)) { collection.clearLocal() }
        verifySuspend(exactly(0)) { ignored.clearLocal() }
        verifySuspend(exactly(1)) { account.refreshUsernameIfMissing() }
    }

    @Test
    fun logged_out_clears_all_three_lists_and_fetches_nothing() = runTest {
        applyLibraryLifecycle(AuthState.LoggedOut, waitlist, collection, ignored, account, logger)

        verifySuspend(exactly(1)) { waitlist.clearLocal() }
        verifySuspend(exactly(1)) { collection.clearLocal() }
        verifySuspend(exactly(1)) { ignored.clearLocal() }
        verifySuspend(exactly(0)) { waitlist.getWaitlist() }
        verifySuspend(exactly(0)) { collection.getCollection() }
        verifySuspend(exactly(0)) { ignored.getIgnored() }
        // A logged-out session has no profile to backfill.
        verifySuspend(exactly(0)) { account.refreshUsernameIfMissing() }
    }

    @Test
    fun a_cancelled_reconcile_stops_the_rest_instead_of_logging_each_as_failed() = runTest {
        everySuspend { waitlist.getWaitlist() } throws CancellationException("account changed")

        assertFailsWith<CancellationException> {
            applyLibraryLifecycle(AuthState.LoggedIn("bob"), waitlist, collection, ignored, account, logger)
        }

        verifySuspend(exactly(0)) { collection.getCollection() }
        verifySuspend(exactly(0)) { ignored.getIgnored() }
    }

    @Test
    fun one_failing_reconcile_is_best_effort_and_the_others_still_run() = runTest {
        everySuspend { waitlist.getWaitlist() } throws RuntimeException("boom")
        everySuspend { collection.getCollection() } returns emptyList()
        everySuspend { ignored.getIgnored() } returns emptyList()

        applyLibraryLifecycle(AuthState.LoggedIn("bob"), waitlist, collection, ignored, account, logger)

        verifySuspend(exactly(1)) { collection.getCollection() }
        verifySuspend(exactly(1)) { ignored.getIgnored() }
        verifySuspend(exactly(1)) { account.refreshUsernameIfMissing() }
    }

    @Test
    fun one_account_replacing_another_wipes_the_first_ones_library_before_syncing_the_second() = runTest {
        everySuspend { waitlist.getWaitlist() } returns emptyList()
        everySuspend { collection.getCollection() } returns emptyList()
        everySuspend { ignored.getIgnored() } returns emptyList()
        val sessions = MutableStateFlow<String?>("alice")
        val auth = object : AuthTokenStore {
            override fun observeSessionId(): Flow<String?> = sessions
            override fun observeAuthState(): Flow<AuthState> = emptyFlow()
            override suspend fun getAccessToken(): String? = null
            override suspend fun getRefreshToken(): String? = null
            override suspend fun getUsername(): String? = null
            override suspend fun getExpiresAtEpochMs(): Long = 0L
            override suspend fun getScopeVersion(): Int = 0
            override suspend fun saveTokens(accessToken: String, refreshToken: String, expiresAtEpochMs: Long, username: String, scopeVersion: Int) = Unit
            override suspend fun updateUsername(username: String) = Unit
            override suspend fun clear() = Unit
        }
        backgroundScope.launch { followLibrarySessions(auth, waitlist, collection, ignored, account, logger) }
        runCurrent()
        verifySuspend(exactly(0)) { waitlist.clearLocal() }

        sessions.value = "bob" // the sign-out in between was never seen
        runCurrent()

        verifySuspend(exactly(1)) { waitlist.clearLocal() }
        verifySuspend(exactly(1)) { collection.clearLocal() }
        verifySuspend(exactly(1)) { ignored.clearLocal() }
        verifySuspend(exactly(2)) { waitlist.getWaitlist() }
    }
}
