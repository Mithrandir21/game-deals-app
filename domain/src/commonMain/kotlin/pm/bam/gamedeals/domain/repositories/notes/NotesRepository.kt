package pm.bam.gamedeals.domain.repositories.notes

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.models.NotedGame
import pm.bam.gamedeals.domain.models.RepoUpdateResult
import pm.bam.gamedeals.domain.models.thumbnail
import pm.bam.gamedeals.domain.source.DealsSource
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.logging.runCatchingLogged

/**
 * The user's per-game ITAD notes (epic #272, P4 #282/#283). No Room cache (schema: none) — the whole
 * gameId→note map is held in memory, lazily loaded once per sign-in on first [observeNote] subscription.
 * [observeNote] is auth-gated: it emits `null` when logged out, and the map belongs to the sign-in that loaded it, so a
 * different account never sees the previous one's notes. Writes are **remote-first** ([setNote] /
 * [deleteNote] confirm the ITAD call before updating the in-memory map) and return [RepoUpdateResult] so
 * the UI can route a logged-out user to sign in. [getNotedGames] is the remote-as-truth reconcile for the
 * "My notes" screen — it enriches each id-only note with its game title + boxart.
 */
interface NotesRepository {
    fun observeNote(gameId: String): Flow<String?>

    /** Like [observeNote], but tells a game with no note apart from notes that haven't loaded or couldn't load. */
    fun observeNoteState(gameId: String): Flow<NoteState>
    suspend fun setNote(gameId: String, note: String): RepoUpdateResult
    suspend fun deleteNote(gameId: String): RepoUpdateResult
    suspend fun getNotedGames(): List<NotedGame>
}

/** A game's note as far as the app knows it. */
sealed interface NoteState {
    /** The account's notes are still loading. */
    data object Loading : NoteState

    /** The account's notes couldn't be loaded, so whether this game has a note is unknown. */
    data object Unavailable : NoteState

    /** The game's note, or null when it has none (or nobody is signed in). */
    data class Known(val text: String?) : NoteState
}

@OptIn(ExperimentalCoroutinesApi::class)
internal class NotesRepositoryImpl(
    private val accountSource: ItadAccountSource,
    private val authTokenStore: AuthTokenStore,
    private val dealsSource: DealsSource,
    private val analytics: Analytics,
    private val logger: Logger,
) : NotesRepository {

    // The notes known for one sign-in. Owned by that session, so a cache left over after a sign-out (whether or not a
    // notes screen was open) is never read as the next account's, and a fetch or write that outlives its session is
    // dropped. [complete] is whether [notes] holds the whole account: a write before the first successful load leaves
    // just that note there, and a failed load leaves it as it was, so the next observer tries the load again.
    private data class SessionNotes(val session: String, val notes: Map<String, String>, val complete: Boolean)

    private val cache = MutableStateFlow<SessionNotes?>(null)

    override fun observeNote(gameId: String): Flow<String?> =
        observeNoteState(gameId).filter { it != NoteState.Loading }.map { (it as? NoteState.Known)?.text }

    override fun observeNoteState(gameId: String): Flow<NoteState> =
        authTokenStore.observeSessionId().flatMapLatest { session ->
            if (session == null) {
                cache.value = null
                flowOf(NoteState.Known(null))
            } else {
                // A note saved this session is known even when the full load failed.
                cache.map { known ->
                    val mine = known?.takeIf { it.session == session }
                    val text = mine?.notes?.get(gameId)
                    if (mine?.complete == true || text != null) NoteState.Known(text) else NoteState.Unavailable
                }.onStart {
                    emit(NoteState.Loading)
                    ensureLoaded(session)
                }
            }
        }

    override suspend fun setNote(gameId: String, note: String): RepoUpdateResult {
        val session = authTokenStore.currentSessionId() ?: return RepoUpdateResult.NOT_LOGGED_IN
        return runCatchingLogged(logger) {
            accountSource.setNote(gameId, note)
            commit(session) { it + (gameId to note) }
            analytics.capture(AnalyticsEvents.NOTE_SAVED, mapOf("game_id" to gameId))
            RepoUpdateResult.UPDATED
        }.getOrDefault(RepoUpdateResult.FAILED)
    }

    override suspend fun deleteNote(gameId: String): RepoUpdateResult {
        val session = authTokenStore.currentSessionId() ?: return RepoUpdateResult.NOT_LOGGED_IN
        return runCatchingLogged(logger) {
            accountSource.removeNote(gameId)
            commit(session) { it - gameId }
            analytics.capture(AnalyticsEvents.NOTE_DELETED, mapOf("game_id" to gameId))
            RepoUpdateResult.UPDATED
        }.getOrDefault(RepoUpdateResult.FAILED)
    }

    /** Applies a confirmed write to [session]'s notes, unless that session has ended. */
    private suspend fun commit(session: String, change: (Map<String, String>) -> Map<String, String>) {
        authTokenStore.ifSessionCurrent(session) {
            cache.update { known ->
                val mine = known?.takeIf { it.session == session } ?: SessionNotes(session, emptyMap(), complete = false)
                mine.copy(notes = change(mine.notes))
            }
        }
    }

    /**
     * Remote-as-truth list of every noted game for the "My notes" screen: re-fetches the notes (also
     * refreshing the in-memory map so [observeNote] stays in sync) and enriches each id-only note with its
     * title + boxart via a best-effort, parallel `/games/info` lookup. A failed lookup falls back to the
     * raw gameId as the title rather than dropping the note.
     */
    override suspend fun getNotedGames(): List<NotedGame> = coroutineScope {
        val session = authTokenStore.currentSessionId() ?: return@coroutineScope emptyList()
        // A failed fetch propagates rather than reading as an account with no notes, and leaves the known notes alone.
        val fetched = accountSource.getNotes()
        // A list that arrives after its account signed out belongs to nobody on screen now.
        authTokenStore.ifSessionCurrent(session) {
            cache.value = SessionNotes(session, fetched.associate { it.gameId to it.note }, complete = true)
        } ?: return@coroutineScope emptyList()
        fetched.map { note ->
            async {
                val game = runCatching { dealsSource.fetchGame(note.gameId) }.getOrNull()
                NotedGame(
                    gameId = note.gameId,
                    note = note.note,
                    title = game?.title?.takeIf { it.isNotBlank() } ?: note.gameId,
                    boxart = game?.artwork?.thumbnail?.takeIf { it.isNotBlank() },
                )
            }
        }.awaitAll()
    }

    private suspend fun ensureLoaded(session: String) {
        if (cache.value?.let { it.session == session && it.complete } == true) return
        val fetched = runCatchingLogged(logger) { accountSource.getNotes() }.getOrNull() ?: return
        authTokenStore.ifSessionCurrent(session) {
            // Notes saved this session are already on the server, and newer than a list that may have left before they did.
            cache.update { known ->
                val saved = known?.takeIf { it.session == session }?.notes.orEmpty()
                SessionNotes(session, fetched.associate { it.gameId to it.note } + saved, complete = true)
            }
        }
    }
}
