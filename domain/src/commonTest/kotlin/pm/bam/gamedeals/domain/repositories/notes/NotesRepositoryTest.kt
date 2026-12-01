package pm.bam.gamedeals.domain.repositories.notes

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.ItadNote
import pm.bam.gamedeals.domain.models.NotedGame
import pm.bam.gamedeals.domain.models.RepoUpdateResult
import pm.bam.gamedeals.domain.source.DealsSource
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.domain.RecordingAnalytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.testing.TestingLoggingListener
import pm.bam.gamedeals.testing.fixtures.game
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotesRepositoryTest {

    private val accountSource: ItadAccountSource = mock(MockMode.autoUnit)
    // Signed in as "s1" by default; null is signed out.
    private val session = MutableStateFlow<String?>("s1")
    private val authTokenStore: AuthTokenStore = object : AuthTokenStore {
        override fun observeAuthState(): Flow<AuthState> = session.map { if (it != null) AuthState.LoggedIn("user") else AuthState.LoggedOut }
        override fun observeSessionId(): Flow<String?> = session
        override suspend fun currentSessionId(): String? = session.value
        override suspend fun getAccessToken(): String? = session.value?.let { "token" }
        override suspend fun getRefreshToken(): String? = null
        override suspend fun getUsername(): String? = null
        override suspend fun getExpiresAtEpochMs(): Long = 0L
        override suspend fun getScopeVersion(): Int = 0
        override suspend fun saveTokens(accessToken: String, refreshToken: String, expiresAtEpochMs: Long, username: String, scopeVersion: Int) = Unit
        override suspend fun updateUsername(username: String) = Unit
        override suspend fun clear() {
            session.value = null
        }
    }
    private val dealsSource: DealsSource = mock(MockMode.autoUnit)
    private val analytics = RecordingAnalytics()

    private fun repo() = NotesRepositoryImpl(accountSource, authTokenStore, dealsSource, analytics, TestingLoggingListener())

    private fun loggedIn(loggedIn: Boolean) {
        session.value = if (loggedIn) "s1" else null
    }

    @Test
    fun the_note_state_is_loading_until_the_notes_arrive_then_tells_a_missing_note_from_a_failed_load() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "Wait for a sale"))
        val repo = repo()

        assertEquals(NoteState.Loading, repo.observeNoteState("g1").first())
        assertEquals(NoteState.Known("Wait for a sale"), repo.observeNoteState("g1").first { it != NoteState.Loading })
        assertEquals(NoteState.Known(null), repo.observeNoteState("g2").first { it != NoteState.Loading })
    }

    @Test
    fun a_failed_load_leaves_the_note_unknown_except_one_saved_this_session() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } throws IllegalStateException("offline")
        val repo = repo()

        assertEquals(NoteState.Unavailable, repo.observeNoteState("g1").first { it != NoteState.Loading })

        repo.setNote("g1", "mine")
        assertEquals(NoteState.Known("mine"), repo.observeNoteState("g1").first { it != NoteState.Loading })
    }

    @Test
    fun another_account_never_sees_the_previous_ones_notes_even_with_no_notes_screen_open() = runTest {
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "alice's note"))
        val repo = repo()
        assertEquals("alice's note", repo.observeNote("g1").first())

        // Nothing observes notes while alice signs out and bob signs in.
        session.value = null
        everySuspend { accountSource.getNotes() } returns emptyList()
        session.value = "s2"

        assertNull(repo.observeNote("g1").first())
    }

    @Test
    fun a_note_saved_as_the_session_ends_is_not_kept_for_the_next_account() = runTest {
        everySuspend { accountSource.getNotes() } returns emptyList()
        everySuspend { accountSource.setNote(any(), any()) } calls { session.value = "s2" } // bob signs in meanwhile
        val repo = repo()

        repo.setNote("g1", "alice's note")

        assertNull(repo.observeNote("g1").first())
    }

    @Test
    fun observeNote_is_null_when_logged_out() = runTest {
        loggedIn(false)
        assertNull(repo().observeNote("g1").first())
    }

    @Test
    fun observeNote_returns_the_loaded_note() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "Wait for a sale"))

        val repo = repo()
        assertEquals("Wait for a sale", repo.observeNote("g1").first())
        assertNull(repo.observeNote("g2").first())
    }

    @Test
    fun setNote_updates_the_observed_note_and_calls_remote() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns emptyList()

        val repo = repo()
        val result = repo.setNote("g1", "Buy under $20")

        assertEquals(RepoUpdateResult.UPDATED, result)
        assertEquals("Buy under $20", repo.observeNote("g1").first())
        verifySuspend(exactly(1)) { accountSource.setNote("g1", "Buy under $20") }
        assertEquals(mapOf("game_id" to "g1"), analytics.propsOf(AnalyticsEvents.NOTE_SAVED))
    }

    @Test
    fun deleteNote_clears_the_observed_note_and_calls_remote() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "note"))

        val repo = repo()
        assertEquals("note", repo.observeNote("g1").first()) // load
        val result = repo.deleteNote("g1")

        assertEquals(RepoUpdateResult.UPDATED, result)
        assertNull(repo.observeNote("g1").first())
        verifySuspend(exactly(1)) { accountSource.removeNote("g1") }
        assertEquals(mapOf("game_id" to "g1"), analytics.propsOf(AnalyticsEvents.NOTE_DELETED))
    }

    @Test
    fun failed_writes_return_failed_and_keep_the_observed_note() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "note"))
        everySuspend { accountSource.setNote(any(), any()) } calls { throw Exception("offline") }
        everySuspend { accountSource.removeNote(any()) } calls { throw Exception("offline") }

        val repo = repo()
        assertEquals("note", repo.observeNote("g1").first()) // load
        assertEquals(RepoUpdateResult.FAILED, repo.setNote("g1", "new"))
        assertEquals(RepoUpdateResult.FAILED, repo.deleteNote("g1"))

        assertEquals("note", repo.observeNote("g1").first())
        assertNull(analytics.propsOf(AnalyticsEvents.NOTE_SAVED))
        assertNull(analytics.propsOf(AnalyticsEvents.NOTE_DELETED))
    }

    @Test
    fun writes_are_no_ops_when_logged_out() = runTest {
        loggedIn(false)

        val repo = repo()
        assertEquals(RepoUpdateResult.NOT_LOGGED_IN, repo.setNote("g1", "x"))
        assertEquals(RepoUpdateResult.NOT_LOGGED_IN, repo.deleteNote("g1"))

        verifySuspend(exactly(0)) { accountSource.setNote(any(), any()) }
        verifySuspend(exactly(0)) { accountSource.removeNote(any()) }
    }

    @Test
    fun getNotedGames_enriches_each_note_with_its_title_and_boxart() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "Wait for a sale"))
        everySuspend { dealsSource.fetchGame("g1") } returns game(gameID = "g1", title = "Halo", thumb = "art")

        val result = repo().getNotedGames()

        assertEquals(listOf(NotedGame("g1", "Wait for a sale", "Halo", "art")), result)
    }

    @Test
    fun getNotedGames_falls_back_to_the_gameId_when_the_lookup_fails() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "note"))
        everySuspend { dealsSource.fetchGame("g1") } calls { throw Exception("info lookup down") }

        val result = repo().getNotedGames()

        assertEquals(listOf(NotedGame("g1", "note", "g1", null)), result)
    }

    @Test
    fun a_failed_load_is_tried_again_instead_of_reading_as_no_notes() = runTest {
        loggedIn(true)
        var fail = true
        everySuspend { accountSource.getNotes() } calls { if (fail) throw Exception("offline") else listOf(ItadNote("g1", "note")) }

        val repo = repo()
        assertNull(repo.observeNote("g1").first())
        fail = false
        assertEquals("note", repo.observeNote("g1").first())
    }

    @Test
    fun a_note_saved_before_the_first_load_does_not_hide_the_others() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotes() } returns listOf(ItadNote("g1", "old"), ItadNote("g2", "other"))

        val repo = repo()
        repo.setNote("g1", "new")

        assertEquals("new", repo.observeNote("g1").first())
        assertEquals("other", repo.observeNote("g2").first())
    }

    @Test
    fun a_failed_notes_list_keeps_the_notes_already_known() = runTest {
        loggedIn(true)
        var fail = false
        everySuspend { accountSource.getNotes() } calls { if (fail) throw Exception("offline") else listOf(ItadNote("g1", "note")) }

        val repo = repo()
        assertEquals("note", repo.observeNote("g1").first())
        fail = true
        assertTrue(runCatching { repo.getNotedGames() }.isFailure)
        assertEquals("note", repo.observeNote("g1").first())
    }

    @Test
    fun getNotedGames_is_empty_when_logged_out() = runTest {
        loggedIn(false)

        assertEquals(emptyList(), repo().getNotedGames())

        verifySuspend(exactly(0)) { accountSource.getNotes() }
    }
}
