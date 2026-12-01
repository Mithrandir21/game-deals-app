package pm.bam.gamedeals.remote.itad.auth.oauth

import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.plugins.auth.providers.BearerTokens
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.domain.auth.AuthSession
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.error
import pm.bam.gamedeals.logging.warn

/**
 * Bridges the persisted [AuthTokenStore] and the [ItadOAuthClient] for Ktor's `Auth { bearer }` plugin
 * (epic #219, Phase 2): supplies the current access token and transparently refreshes on 401.
 *
 * On refresh success the new tokens are persisted (preserving the stored username). The session is cleared
 * only when ITAD rejects the refresh token; a network, server or rate-limit failure keeps it for the next attempt.
 */
class ItadTokenProvider(
    private val authTokenStore: AuthTokenStore,
    private val oauthClient: ItadOAuthClient,
    private val clock: Clock,
    private val logger: Logger,
) {

    // Which sign-in each recently sent access token belongs to, so a 401 can be traced back to its account.
    private val sessionByAccessToken = mutableMapOf<String, String>()
    private val sessionsLock = Mutex()

    /** Current tokens for the bearer plugin's `loadTokens`, or null when logged out. */
    suspend fun currentBearerTokens(): BearerTokens? {
        val session = authTokenStore.getSession() ?: return null
        remember(session)
        return BearerTokens(session.accessToken, session.refreshToken)
    }

    /**
     * Refresh handler for the bearer plugin's `refreshTokens` (called on 401). [failedAccessToken] is the token the
     * rejected request carried. A request that started under an account that has since signed out is not retried with
     * the new account's tokens: replaying it would, for example, save one account's note to another.
     */
    suspend fun refresh(failedAccessToken: String? = null): BearerTokens? {
        val session = authTokenStore.getSession() ?: run {
            authTokenStore.clear()
            return null
        }
        val requestSession = failedAccessToken?.let { sessionsLock.withLock { sessionByAccessToken[it] } }
        if (requestSession != null && requestSession != session.id) return null
        // Another request already refreshed this session: retry with its tokens rather than spend the refresh token twice.
        if (failedAccessToken != null && failedAccessToken != session.accessToken) {
            return BearerTokens(session.accessToken, session.refreshToken)
        }
        val refresh = session.refreshToken.takeIf { it.isNotEmpty() } ?: return clearAndNull(session.id)
        return try {
            val token = oauthClient.refreshToken(refresh)
            val newRefresh = token.refreshToken ?: refresh
            // A refresh keeps the session's username and scope version, and is dropped if the user signed out meanwhile.
            val saved = authTokenStore.saveRefreshedTokens(
                sessionId = session.id,
                accessToken = token.accessToken,
                refreshToken = newRefresh,
                expiresAtEpochMs = clock.nowMillis() + token.expiresIn * 1000L,
            )
            if (!saved) return null
            remember(AuthSession(session.id, token.accessToken, newRefresh))
            BearerTokens(token.accessToken, newRefresh)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: ClientRequestException) {
            if (e.response.status in DEFINITIVE_REJECTIONS) {
                if (e.isRevokedGrant()) {
                    // The user's own grant ended (revoked on ITAD, or expired): an ordinary sign-out, not a defect.
                    warn(logger, throwable = e) { "ITAD refresh token revoked or expired; clearing session" }
                } else {
                    error(logger, throwable = e) { "ITAD rejected the refresh token; clearing session" }
                }
                clearAndNull(session.id)
            } else {
                keepSession(e)
            }
        } catch (t: Throwable) {
            keepSession(t)
        }
    }

    /**
     * OAuth's `invalid_grant` is specific to this user's refresh token. Other rejections (`invalid_client`,
     * `invalid_request`) point at the app's own credentials or request and would hit every user, so they stay errors.
     */
    private suspend fun ClientRequestException.isRevokedGrant(): Boolean =
        try {
            "invalid_grant" in response.bodyAsText()
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Throwable) {
            false
        }

    private fun keepSession(t: Throwable): BearerTokens? {
        error(logger, throwable = t) { "ITAD token refresh failed; keeping the session for the next attempt" }
        return null
    }

    // Only the session that was refreshed is signed out; a newer sign-in is left alone.
    private suspend fun clearAndNull(sessionId: String): BearerTokens? {
        authTokenStore.clearIfSession(sessionId)
        return null
    }

    private suspend fun remember(session: AuthSession) {
        sessionsLock.withLock {
            if (sessionByAccessToken.size >= MAX_REMEMBERED_TOKENS) sessionByAccessToken.remove(sessionByAccessToken.keys.first())
            sessionByAccessToken[session.accessToken] = session.id
        }
    }

    private companion object {
        // OAuth answers a revoked or expired refresh token with 400 (invalid_grant) or 401 (invalid_client).
        val DEFINITIVE_REJECTIONS = setOf(HttpStatusCode.BadRequest, HttpStatusCode.Unauthorized)

        // A few sign-ins' worth of tokens; older ones belong to requests long finished.
        const val MAX_REMEMBERED_TOKENS = 16
    }
}
