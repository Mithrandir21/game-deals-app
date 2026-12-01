package pm.bam.gamedeals.domain.auth

import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import pm.bam.gamedeals.common.exceptions.StorageUnavailableException
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.storage.getNullable
import pm.bam.gamedeals.common.storage.save
import pm.bam.gamedeals.domain.models.AuthState

/**
 * Persists the ITAD OAuth token set (epic #219, Phase 2) via [Storage] and exposes the derived
 * [AuthState] reactively — mirroring `RegionRepository`'s lazily-seeded `StateFlow` pattern so the
 * UI re-renders the moment the user logs in or out.
 *
 * SECURITY: this is wired to the SECURE_QUALIFIER [Storage] — encrypted at rest via the Android Keystore
 * (AES/GCM) and the iOS Keychain (#239), not the plain settings store. The token shape and key string are
 * unchanged; only the backing store differs.
 */
interface AuthTokenStore {
    fun observeAuthState(): Flow<AuthState>
    suspend fun getAccessToken(): String?
    suspend fun getRefreshToken(): String?

    /** The signed-in username, or null if logged out. Preserved across token refreshes. */
    suspend fun getUsername(): String?

    /** Epoch-millisecond access-token expiry, or `0L` if nothing is stored. */
    suspend fun getExpiresAtEpochMs(): Long

    /**
     * The OAuth scope version the persisted token was granted under (see [CURRENT_SCOPE_VERSION]), or
     * `0` if nothing is stored. A token-refresh must preserve this (refreshing grants no new scopes).
     */
    suspend fun getScopeVersion(): Int

    suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
        expiresAtEpochMs: Long,
        username: String,
        scopeVersion: Int,
    )

    /**
     * Fills in the username on the already-stored token, leaving the token material untouched.
     *
     * Exists for the case where login succeeded but the `/user/info` fetch that follows it did not, which
     * persists a blank username the user is otherwise stuck with until they sign out and back in. Scoped
     * to just this field rather than going through [saveTokens] so a concurrent token refresh can't be
     * clobbered by a stale access token read moments earlier. No-op when logged out or when [username]
     * is blank.
     *
     * The backfill runs at app scope on login, concurrently with the ITAD 401-refresh path and with a
     * logout the user can trigger at any moment, so implementations must serialise it against the other
     * mutations rather than relying on the narrow field scope alone.
     */
    suspend fun updateUsername(username: String)

    suspend fun clear()

    /**
     * The current sign-in's id, or null when signed out. Every sign-in gets a new one and token refreshes keep it, so
     * work that started under one account can tell when the account it was for has gone.
     */
    suspend fun currentSessionId(): String? = getAccessToken()?.let { "" }

    /** [currentSessionId] as it changes. */
    fun observeSessionId(): Flow<String?> =
        observeAuthState().map { if (it is AuthState.LoggedIn) "" else null }.distinctUntilChanged()

    /**
     * Runs [block] only while [sessionId] is still the signed-in session, and returns null without running it once that
     * session has ended. Sign-in, refresh and sign-out wait for it, so none can land between the check and the write:
     * a sign-out either comes after the write (and the clear that follows it wipes it) or rejects it. [block] must be a
     * quick local write that doesn't call back into this store.
     */
    suspend fun <T> ifSessionCurrent(sessionId: String, block: suspend () -> T): T? =
        if (currentSessionId() == sessionId) block() else null

    /** The current tokens with the sign-in they belong to, or null when signed out. */
    suspend fun getSession(): AuthSession? {
        val access = getAccessToken() ?: return null
        return AuthSession(id = currentSessionId().orEmpty(), accessToken = access, refreshToken = getRefreshToken().orEmpty())
    }

    /**
     * Saves refreshed tokens for [sessionId], keeping its username and scope version. False, and nothing saved, when
     * that sign-in has ended: a refresh for a previous account must not overwrite the current one.
     */
    suspend fun saveRefreshedTokens(sessionId: String, accessToken: String, refreshToken: String, expiresAtEpochMs: Long): Boolean {
        if (currentSessionId() != sessionId) return false
        saveTokens(accessToken, refreshToken, expiresAtEpochMs, getUsername().orEmpty(), getScopeVersion())
        return true
    }

    /** Signs out only if [sessionId] is still the signed-in session. */
    suspend fun clearIfSession(sessionId: String) {
        if (currentSessionId() == sessionId) clear()
    }
}

/** The tokens of one sign-in, read together so they can't come from two different ones. */
data class AuthSession(val id: String, val accessToken: String, val refreshToken: String)

internal const val AUTH_TOKEN_KEY = "itad_auth_token"

/**
 * Bumped whenever the requested OAuth scope set changes (see
 * [pm.bam.gamedeals.remote.itad.auth.oauth.ItadOAuthConfig.SCOPES]). A persisted token stamped with a
 * lower [StoredAuthToken.scopeVersion] drives `AuthState.LoggedIn(needsReconnect = true)` so the UI can
 * prompt a re-authentication to grant the newer scopes (#273).
 *
 * History: v1 added notifications/ignored/notes/profiles on top of the original #219 scope set (v0).
 */
const val CURRENT_SCOPE_VERSION = 1

@Serializable
internal data class StoredAuthToken(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochMs: Long,
    val username: String,
    // Defaults to 0 so a token persisted before this field existed (the original scope set) reads
    // back as the legacy version → needsReconnect, exactly as intended for already-signed-in users.
    val scopeVersion: Int = 0,
    // New on every sign-in, kept by refreshes. A token saved before this field existed reads back as "", one session.
    val sessionId: String = "",
)

internal class AuthTokenStoreImpl(
    private val storage: Storage,
) : AuthTokenStore {

    // Reactive source of truth, lazily seeded from [storage] on first access (null = not yet loaded).
    private val authState = MutableStateFlow<AuthState?>(null)

    // The signed-in session's id, seeded alongside [authState]; NOT_LOADED until then.
    private val sessionId = MutableStateFlow<String?>(NOT_LOADED)

    /**
     * Serialises every mutation. [updateUsername] is a read-modify-write, and the three writers run
     * concurrently by design — the username backfill is kicked off at app scope on login, the ITAD
     * token refresh writes from whichever request hit a 401, and the user can sign out at any point.
     * Unsynchronised, a backfill that loaded before a logout would re-save the old token afterwards and
     * silently resurrect a dead session; the same interleaving against a refresh would roll the tokens
     * back to the pre-refresh pair.
     */
    private val mutex = Mutex()

    override fun observeAuthState(): Flow<AuthState> =
        authState
            // Only fills a state that is still unread: a login or logout that lands while this read is suspended is newer.
            .onStart { seedIfReadable() }
            .filterNotNull()

    override fun observeSessionId(): Flow<String?> =
        sessionId.onStart { seedIfReadable() }.filter { it != NOT_LOADED }

    override suspend fun currentSessionId(): String? {
        seed()
        return sessionId.value.takeIf { it != NOT_LOADED }
    }

    override suspend fun <T> ifSessionCurrent(sessionId: String, block: suspend () -> T): T? =
        mutex.withLock { if (loadFromStorage()?.sessionId == sessionId) block() else null }

    override suspend fun getSession(): AuthSession? =
        loadFromStorage()?.let { AuthSession(id = it.sessionId, accessToken = it.accessToken, refreshToken = it.refreshToken) }

    override suspend fun saveRefreshedTokens(sessionId: String, accessToken: String, refreshToken: String, expiresAtEpochMs: Long): Boolean =
        mutex.withLock {
            val current = loadFromStorage()?.takeIf { it.sessionId == sessionId } ?: return@withLock false
            val token = current.copy(accessToken = accessToken, refreshToken = refreshToken, expiresAtEpochMs = expiresAtEpochMs)
            storage.save(AUTH_TOKEN_KEY, token)
            publish(token)
            true
        }

    override suspend fun clearIfSession(sessionId: String) {
        mutex.withLock {
            if (loadFromStorage()?.sessionId != sessionId) return@withLock
            storage.remove(AUTH_TOKEN_KEY)
            publish(null)
        }
    }

    private suspend fun seed() {
        if (authState.value != null && sessionId.value != NOT_LOADED) return
        seedWith(readStorage())
    }

    // Storage that can't be read yet leaves observers waiting rather than told "signed out"; the next successful read fills it.
    private suspend fun seedIfReadable() {
        try {
            seed()
        } catch (_: StorageUnavailableException) {
        }
    }

    // Fills a state that is still unread: a login or logout that lands while this read is suspended is newer.
    private fun seedWith(stored: StoredAuthToken?) {
        authState.compareAndSet(null, stored.toAuthState())
        sessionId.compareAndSet(NOT_LOADED, stored?.sessionId)
    }

    private fun publish(token: StoredAuthToken?) {
        sessionId.value = token?.sessionId
        authState.value = token.toAuthState()
    }

    override suspend fun getAccessToken(): String? = loadFromStorage()?.accessToken

    override suspend fun getRefreshToken(): String? = loadFromStorage()?.refreshToken

    override suspend fun getUsername(): String? = loadFromStorage()?.username

    override suspend fun getExpiresAtEpochMs(): Long = loadFromStorage()?.expiresAtEpochMs ?: 0L

    override suspend fun getScopeVersion(): Int = loadFromStorage()?.scopeVersion ?: 0

    override suspend fun saveTokens(
        accessToken: String,
        refreshToken: String,
        expiresAtEpochMs: Long,
        username: String,
        scopeVersion: Int,
    ) {
        // A sign-in: it starts a new session. Refreshes go through [saveRefreshedTokens], which keep the session.
        val token = StoredAuthToken(accessToken, refreshToken, expiresAtEpochMs, username, scopeVersion, sessionId = newSessionId())
        mutex.withLock {
            storage.save(AUTH_TOKEN_KEY, token)
            publish(token)
        }
    }

    override suspend fun updateUsername(username: String) {
        if (username.isBlank()) return
        mutex.withLock {
            val current = loadFromStorage() ?: return
            val updated = current.copy(username = username)
            storage.save(AUTH_TOKEN_KEY, updated)
            publish(updated)
        }
    }

    override suspend fun clear() {
        mutex.withLock {
            storage.remove(AUTH_TOKEN_KEY)
            publish(null)
        }
    }

    // A token that can't be decoded counts as signed out. Storage that can't be read right now (a locked Keychain) and a
    // cancelled read are rethrown: taken for "signed out", either would sign the user out and clear their library.
    private suspend fun readStorage(): StoredAuthToken? =
        try {
            storage.getNullable<StoredAuthToken>(AUTH_TOKEN_KEY)
        } catch (e: CancellationException) {
            throw e
        } catch (e: StorageUnavailableException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun loadFromStorage(): StoredAuthToken? = readStorage().also(::seedWith)

    @OptIn(ExperimentalStdlibApi::class)
    private fun newSessionId(): String = Random.nextLong().toHexString()

    private fun StoredAuthToken?.toAuthState(): AuthState =
        this?.let { AuthState.LoggedIn(it.username, needsReconnect = it.scopeVersion < CURRENT_SCOPE_VERSION) }
            ?: AuthState.LoggedOut
}

/** [AuthTokenStoreImpl]'s session id before storage has been read (distinct from null, "signed out"). */
private const val NOT_LOADED = "\u0000not-loaded"
