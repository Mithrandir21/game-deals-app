package pm.bam.gamedeals.domain.auth

import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.common.exceptions.StorageUnavailableException
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.domain.models.AuthState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AuthTokenStoreImplTest {

    // In-memory [Storage] that actually (de)serializes with the given strategies, so the [StoredAuthToken]
    // round-trip — including the scopeVersion default for legacy blobs — is exercised faithfully.
    private val backing = mutableMapOf<String, String>()
    private val json = Json { ignoreUnknownKeys = true }

    /** Lets a test park a reader *after* it has taken its snapshot, to interleave a competing writer. */
    private var afterRead: (suspend () -> Unit)? = null

    /** Reads throw as a locked iOS Keychain does before first unlock. */
    private var locked = false

    private val storage = object : Storage {
        override suspend fun <T : Any> get(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T =
            getNullable(storageKey, deserializationStrategy, defaultValue) ?: error("no value for $storageKey")

        override suspend fun <T : Any> getNullable(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T? {
            if (locked) throw StorageUnavailableException(storageKey, "locked")
            val value = backing[storageKey]?.let { json.decodeFromString(deserializationStrategy, it) } ?: defaultValue
            afterRead?.invoke()
            return value
        }

        override suspend fun <T : Any> save(storageKey: String, data: T, serializationStrategy: SerializationStrategy<T>, overwrite: Boolean): Boolean {
            backing[storageKey] = json.encodeToString(serializationStrategy, data)
            return true
        }

        override suspend fun containsKey(storageKey: String): Boolean = backing.containsKey(storageKey)
        override suspend fun remove(storageKey: String): Boolean = backing.remove(storageKey) != null
    }

    private val store = AuthTokenStoreImpl(storage)

    @Test
    fun fresh_login_at_current_scope_version_does_not_need_reconnect() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)

        val state = store.observeAuthState().first()
        assertIs<AuthState.LoggedIn>(state)
        assertEquals("bob", state.username)
        assertFalse(state.needsReconnect)
        assertEquals(CURRENT_SCOPE_VERSION, store.getScopeVersion())
    }

    @Test
    fun updateUsername_fills_in_a_blank_name_without_disturbing_the_token() = runTest {
        // The shape a login that outlived a failed /user/info leaves behind.
        store.saveTokens("AT", "RT", expiresAtEpochMs = 99L, username = "", scopeVersion = CURRENT_SCOPE_VERSION)

        store.updateUsername("bob")

        val state = store.observeAuthState().first()
        assertIs<AuthState.LoggedIn>(state)
        assertEquals("bob", state.username)
        assertEquals("AT", store.getAccessToken())
        assertEquals("RT", store.getRefreshToken())
        assertEquals(99L, store.getExpiresAtEpochMs())
        assertEquals(CURRENT_SCOPE_VERSION, store.getScopeVersion())
    }

    @Test
    fun updateUsername_ignores_a_blank_name() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)

        store.updateUsername("")

        assertEquals("bob", store.getUsername())
    }

    @Test
    fun updateUsername_on_a_logged_out_store_does_not_create_a_session() = runTest {
        store.updateUsername("bob")

        assertIs<AuthState.LoggedOut>(store.observeAuthState().first())
    }

    @Test
    fun token_from_an_older_scope_version_needs_reconnect() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION - 1)

        val state = store.observeAuthState().first()
        assertIs<AuthState.LoggedIn>(state)
        assertTrue(state.needsReconnect)
    }

    @Test
    fun legacy_token_without_a_scope_version_field_needs_reconnect() = runTest {
        // A token persisted before scopeVersion existed (the original scope set) — no scopeVersion key.
        backing[AUTH_TOKEN_KEY] =
            """{"accessToken":"AT","refreshToken":"RT","expiresAtEpochMs":0,"username":"bob"}"""

        val state = store.observeAuthState().first()
        assertIs<AuthState.LoggedIn>(state)
        assertTrue(state.needsReconnect) // scopeVersion defaults to 0 < CURRENT ⇒ prompt reconnect
        assertEquals(0, store.getScopeVersion())
    }

    @Test
    fun clear_resets_to_logged_out() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        store.clear()

        assertEquals(AuthState.LoggedOut, store.observeAuthState().first())
        assertFalse(backing.containsKey(AUTH_TOKEN_KEY))
    }
    @Test
    fun a_logout_during_a_username_backfill_is_not_undone_by_it() = runTest {
        // The backfill is fired at app scope on login while the user can still hit "sign out", so its
        // read-modify-write genuinely races a clear(). Unsynchronised, the stale snapshot gets written
        // back after the wipe and the user is silently signed in again on a token that's already gone.
        store.saveTokens("AT", "RT", expiresAtEpochMs = 99L, username = "", scopeVersion = CURRENT_SCOPE_VERSION)

        val readGate = CompletableDeferred<Unit>()
        afterRead = {
            afterRead = null // one-shot: only the backfill's own read parks
            readGate.await()
        }

        val backfill = launch { store.updateUsername("bob") }
        runCurrent() // parked holding a pre-logout snapshot

        val logout = launch { store.clear() }
        runCurrent()

        readGate.complete(Unit)
        backfill.join()
        logout.join()

        assertIs<AuthState.LoggedOut>(store.observeAuthState().first())
        assertNull(store.getAccessToken())
        assertFalse(backing.containsKey(AUTH_TOKEN_KEY))
    }


    @Test
    fun a_login_that_lands_while_the_first_read_is_in_flight_is_kept() = runTest {
        val gate = CompletableDeferred<Unit>()
        afterRead = { gate.await() }
        val firstObserver = launch { store.observeAuthState().first() }
        runCurrent() // the first read has seen no token and is parked

        afterRead = null
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        gate.complete(Unit)
        firstObserver.join()

        assertIs<AuthState.LoggedIn>(store.observeAuthState().first())
    }

    @Test
    fun a_cancelled_first_read_does_not_leave_a_signed_in_user_signed_out() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        val fresh = AuthTokenStoreImpl(storage) // a new launch: nothing read yet
        afterRead = { CompletableDeferred<Unit>().await() } // never returns
        val firstObserver = launch { fresh.observeAuthState().first() }
        runCurrent()
        firstObserver.cancel()
        runCurrent()

        afterRead = null
        assertIs<AuthState.LoggedIn>(fresh.observeAuthState().first())
    }

    @Test
    fun every_sign_in_starts_a_new_session_and_a_refresh_keeps_it() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "alice", scopeVersion = CURRENT_SCOPE_VERSION)
        val alice = assertNotNull(store.currentSessionId())

        assertTrue(store.saveRefreshedTokens(alice, "AT2", "RT2", expiresAtEpochMs = 5L))
        assertEquals(alice, store.currentSessionId())
        assertEquals("alice", store.getUsername())

        store.clear()
        assertNull(store.currentSessionId())
        store.saveTokens("BT", "BRT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        assertNotEquals(alice, store.currentSessionId())
    }

    @Test
    fun work_for_a_session_that_ended_is_not_committed() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "alice", scopeVersion = CURRENT_SCOPE_VERSION)
        val alice = assertNotNull(store.currentSessionId())
        assertEquals("written", store.ifSessionCurrent(alice) { "written" })

        store.clear()
        store.saveTokens("BT", "BRT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)

        assertNull(store.ifSessionCurrent(alice) { "written" })
        assertFalse(store.saveRefreshedTokens(alice, "AT2", "RT2", expiresAtEpochMs = 5L))
        store.clearIfSession(alice)
        assertEquals("BT", store.getAccessToken())
    }

    @Test
    fun a_token_saved_before_sessions_existed_reads_as_one_session() = runTest {
        backing[AUTH_TOKEN_KEY] = """{"accessToken":"AT","refreshToken":"RT","expiresAtEpochMs":0,"username":"bob","scopeVersion":1}"""

        assertEquals("", AuthTokenStoreImpl(storage).currentSessionId())
    }

    @Test
    fun a_locked_store_is_not_read_as_signed_out() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        val session = store.currentSessionId()
        val fresh = AuthTokenStoreImpl(storage) // a launch before first unlock: nothing read yet
        locked = true
        val seen = mutableListOf<String?>()
        val observer = launch { fresh.observeSessionId().collect { seen += it } }
        runCurrent()

        assertEquals(emptyList(), seen)
        assertFailsWith<StorageUnavailableException> { fresh.currentSessionId() }
        assertFailsWith<StorageUnavailableException> { fresh.getSession() }

        locked = false
        assertEquals("AT", fresh.getAccessToken())
        runCurrent()
        assertEquals(listOf(session), seen)
        observer.cancel()
    }

    @Test
    fun a_locked_store_does_not_sign_out() = runTest {
        store.saveTokens("AT", "RT", expiresAtEpochMs = 0L, username = "bob", scopeVersion = CURRENT_SCOPE_VERSION)
        val session = assertNotNull(store.currentSessionId())
        locked = true

        assertFailsWith<StorageUnavailableException> { store.clearIfSession(session) }
        assertFailsWith<StorageUnavailableException> { store.saveRefreshedTokens(session, "AT2", "RT2", expiresAtEpochMs = 5L) }

        locked = false
        assertEquals("AT", store.getAccessToken())
        assertIs<AuthState.LoggedIn>(store.observeAuthState().first())
    }

    @Test
    fun a_token_that_cannot_be_decoded_still_reads_as_signed_out() = runTest {
        backing[AUTH_TOKEN_KEY] = "not json"

        assertNull(AuthTokenStoreImpl(storage).currentSessionId())
    }
}
