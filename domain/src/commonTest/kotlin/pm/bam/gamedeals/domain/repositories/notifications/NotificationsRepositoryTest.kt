package pm.bam.gamedeals.domain.repositories.notifications

import dev.mokkery.MockMode
import dev.mokkery.answering.calls
import dev.mokkery.answering.returns
import dev.mokkery.answering.throws
import dev.mokkery.every
import dev.mokkery.everySuspend
import dev.mokkery.matcher.any
import dev.mokkery.mock
import dev.mokkery.verify.VerifyMode.Companion.exactly
import dev.mokkery.verifySuspend
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.time.Instant
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.domain.RecordingAnalytics
import pm.bam.gamedeals.domain.auth.AuthTokenStore
import pm.bam.gamedeals.domain.models.AuthState
import pm.bam.gamedeals.domain.models.GameArtwork
import pm.bam.gamedeals.domain.models.ItadNotification
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.NotificationDetail
import pm.bam.gamedeals.domain.models.NotificationGame
import pm.bam.gamedeals.domain.models.WaitlistEntry
import pm.bam.gamedeals.domain.source.DealsSource
import pm.bam.gamedeals.domain.source.ItadAccountSource
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.testing.fixtures.game
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NotificationsRepositoryTest {

    private val accountSource: ItadAccountSource = mock(MockMode.autoUnit) {
        everySuspend { getWaitlist() } returns emptyList()
    }
    private val dealsSource: DealsSource = mock(MockMode.autoUnit) {
        everySuspend { fetchGame(any()) } throws IllegalStateException("no art")
    }
    private val authTokenStore: AuthTokenStore = mock(MockMode.autoUnit)
    private val analytics = RecordingAnalytics()
    private val store = FakeNotificationCacheStore()

    // Fixed "now" one day after the sample notifications, so they sit inside the 7-day retention window.
    private var now = Instant.parse("2026-06-13T00:00:00Z").toEpochMilliseconds()
    private val clock = Clock { now }

    private fun repo() = NotificationsRepositoryImpl(accountSource, dealsSource, authTokenStore, store, clock, analytics)

    private fun notification(id: String, read: Boolean) =
        ItadNotification(id = id, type = "waitlist", title = id, timestamp = "2026-06-12T00:00:00+00:00", read = read)

    private fun notification(id: String, read: Boolean, day: String) =
        ItadNotification(id = id, type = "waitlist", title = id, timestamp = "${day}T09:00:00+00:00", read = read)

    private fun detail(id: String, vararg gameIds: String) =
        NotificationDetail(id, gameIds.map { NotificationDealGame(gameId = it, title = it) })

    /** The list's unread entry ids — what the old entry-count tally was derived from. */
    private suspend fun NotificationsRepository.unreadIds() =
        observeNotifications().first().filterNot { it.read }.map { it.id }

    private fun loggedIn(loggedIn: Boolean) {
        every { authTokenStore.observeAuthState() } returns
            flowOf(if (loggedIn) AuthState.LoggedIn("user") else AuthState.LoggedOut)
        everySuspend { authTokenStore.getAccessToken() } returns if (loggedIn) "token" else null
    }

    // --- When the list is refetched ---

    @Test
    fun list_refresh_is_due_just_after_the_next_expected_batch_or_at_the_cap() {
        val batch = Instant.parse("2026-06-12T04:00:00Z").toEpochMilliseconds()
        val hour = 60L * 60 * 1000

        // Fetched 04:30: the next batch is ~10:00, but the 3-hour cap (07:30) comes first.
        assertEquals(batch + hour / 2 + MAX_LIST_AGE_MILLIS, listRefreshDueAt(batch + hour / 2, batch))
        // Fetched 09:00: the 10:00 batch (+ grace) comes before the cap.
        assertEquals(batch + BATCH_INTERVAL_MILLIS + BATCH_GRACE_MILLIS, listRefreshDueAt(batch + 5 * hour, batch))
        // Fetched days after the newest notification: phased to the next batch of that rhythm.
        assertEquals(batch + 3 * BATCH_INTERVAL_MILLIS + BATCH_GRACE_MILLIS, listRefreshDueAt(batch + 2 * BATCH_INTERVAL_MILLIS + 5 * hour, batch))
    }

    @Test
    fun list_refresh_falls_back_to_the_cap_without_notifications_and_tolerates_a_clock_behind_the_server() {
        assertEquals(1_000L + MAX_LIST_AGE_MILLIS, listRefreshDueAt(1_000L, null))
        val batch = 10L * BATCH_INTERVAL_MILLIS
        // The device clock reads a minute before the newest notification: not due at once, just capped as usual.
        assertEquals(batch - 60_000 + MAX_LIST_AGE_MILLIS, listRefreshDueAt(batch - 60_000, batch))
    }

    @Test
    fun the_list_is_reused_until_a_refresh_is_due_then_refetched() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))

        val repo = repo()
        repo.getNotifications()
        repo.getNotifications() // e.g. the list screen opening right after launch
        verifySuspend(exactly(1)) { accountSource.getNotifications() }

        now += MAX_LIST_AGE_MILLIS
        repo.getNotifications()
        verifySuspend(exactly(1)) { accountSource.getNotifications() } // one more (verified calls aren't recounted)
    }

    @Test
    fun a_forced_refresh_always_refetches() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))

        val repo = repo()
        repo.getNotifications()
        repo.getNotifications(force = true)

        verifySuspend(exactly(2)) { accountSource.getNotifications() }
    }

    @Test
    fun the_list_details_and_badge_survive_a_restart_without_refetching() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g1")
        repo().apply {
            getNotifications()
            getNotificationDetail("n1")
        }

        val restarted = repo() // a new process: same device store
        assertEquals(listOf("n1"), restarted.getNotifications().map { it.id })
        restarted.resolveUnreadGames()
        assertEquals(1, restarted.observeUnreadGameCount().first())
        assertEquals(listOf("g1"), restarted.getNotificationDetail("n1").games.map { it.gameId })

        verifySuspend(exactly(1)) { accountSource.getNotifications() }
        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("n1") }
    }

    // --- List contents and writes ---

    @Test
    fun unread_game_count_is_zero_when_logged_out() = runTest {
        loggedIn(false)

        val repo = repo()
        repo.getNotifications() // no-op when logged out

        assertEquals(0, repo.observeUnreadGameCount().first())
    }

    @Test
    fun loaded_list_keeps_read_state() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns
            listOf(notification("n1", read = false), notification("n2", read = false), notification("n3", read = true))

        val repo = repo()
        repo.getNotifications()

        assertEquals(listOf("n1", "n2"), repo.unreadIds())
    }

    @Test
    fun getNotifications_drops_anything_older_than_seven_days_even_if_unread() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(
            // now = 2026-06-13: 1 day old (kept) and 8 days old (dropped, despite being unread).
            ItadNotification("recent", "waitlist", "recent", "2026-06-12T00:00:00+00:00", read = false),
            ItadNotification("stale", "waitlist", "stale", "2026-06-05T00:00:00+00:00", read = false),
        )

        val repo = repo()
        val loaded = repo.getNotifications()

        assertEquals(listOf("recent"), loaded.map { it.id })
        assertEquals(listOf("recent"), repo.unreadIds()) // the stale unread one no longer counts
    }

    @Test
    fun a_kept_notification_ages_out_of_the_list_without_a_refetch() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))

        val repo = repo()
        repo.getNotifications()
        now += RETENTION_MILLIS

        assertEquals(emptyList(), repo.observeNotifications().first())
    }

    @Test
    fun markRead_marks_one_calls_remote_and_keeps_the_read_state_on_the_device() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns
            listOf(notification("n1", read = false), notification("n2", read = false))

        val repo = repo()
        repo.getNotifications()
        repo.markRead("n1")

        assertEquals(listOf("n2"), repo.unreadIds())
        val restarted = repo()
        restarted.getNotifications() // reused from the device, not refetched
        assertEquals(listOf("n2"), restarted.unreadIds())
        verifySuspend(exactly(1)) { accountSource.markNotificationRead("n1") }
        assertTrue(analytics.events.contains(AnalyticsEvents.NOTIFICATION_MARKED_READ))
    }

    @Test
    fun markAllRead_zeroes_unread_and_calls_remote() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns
            listOf(notification("n1", read = false), notification("n2", read = false))

        val repo = repo()
        repo.getNotifications()
        repo.markAllRead()

        assertEquals(emptyList(), repo.unreadIds())
        verifySuspend(exactly(1)) { accountSource.markAllNotificationsRead() }
        assertTrue(analytics.events.contains(AnalyticsEvents.NOTIFICATIONS_MARKED_ALL_READ))
    }

    @Test
    fun writes_are_no_ops_when_logged_out() = runTest {
        loggedIn(false)

        val repo = repo()
        repo.markRead("n1")
        repo.markAllRead()

        verifySuspend(exactly(0)) { accountSource.markNotificationRead("n1") }
        verifySuspend(exactly(0)) { accountSource.markAllNotificationsRead() }
    }

    @Test
    fun clearLocal_wipes_the_device_copy_so_the_next_account_starts_clean() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g1")
        val repo = repo()
        repo.getNotifications()
        repo.getNotificationDetail("n1")

        repo.clearLocal()

        assertNull(store.stored)
        assertEquals(emptyList(), repo.observeNotifications().first())
        repo.getNotifications() // the next account's first load fetches rather than reusing
        verifySuspend(exactly(2)) { accountSource.getNotifications() }
    }

    @Test
    fun getWaitlistGames_returns_source_games_when_logged_in() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationGames("n1") } returns
            listOf(NotificationGame("g1", "Halo"), NotificationGame("g2", "Hades"))

        assertEquals(
            listOf(NotificationGame("g1", "Halo"), NotificationGame("g2", "Hades")),
            repo().getWaitlistGames("n1"),
        )
    }

    @Test
    fun getWaitlistGames_is_empty_when_logged_out_without_calling_remote() = runTest {
        loggedIn(false)

        assertEquals(emptyList(), repo().getWaitlistGames("n1"))

        verifySuspend(exactly(0)) { accountSource.getWaitlistNotificationGames(any()) }
    }

    // --- Details and art ---

    @Test
    fun a_detail_is_fetched_once_and_kept_across_reloads() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g1")

        val repo = repo()
        repo.getNotifications()
        repo.getNotificationDetail("n1")
        now += 2 * 24 * 60 * 60 * 1000 // days later, still listed
        repo.getNotifications(force = true)
        repo.getNotificationDetail("n1")

        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("n1") }
    }

    @Test
    fun a_detail_and_its_art_are_dropped_once_its_notification_leaves_the_list() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g1")
        everySuspend { accountSource.getWaitlist() } returns listOf(WaitlistEntry(gameId = "g1", title = "g1", artwork = GameArtwork(banner400 = "art-g1")))
        val repo = repo()
        repo.getNotifications()
        repo.getNotificationDetail("n1")

        everySuspend { accountSource.getNotifications() } returns emptyList()
        repo.getNotifications(force = true)

        assertEquals(emptyMap(), store.stored?.details)
        assertEquals(emptyMap(), store.stored?.art)
    }

    @Test
    fun getNotificationDetail_joins_waitlist_art() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns
            NotificationDetail("n1", listOf(NotificationDealGame(gameId = "g1", title = "Halo")))
        everySuspend { accountSource.getWaitlist() } returns
            listOf(WaitlistEntry(gameId = "g1", title = "Halo", artwork = GameArtwork(banner400 = "art-g1")))

        val repo = repo()
        val first = repo.getNotificationDetail("n1")
        val second = repo.getNotificationDetail("n1")

        assertEquals("art-g1", first.games.single().artwork.banner400)
        assertEquals(first, second)
        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("n1") }
        verifySuspend(exactly(1)) { accountSource.getWaitlist() } // the art is known now: no further waitlist fetch
        verifySuspend(exactly(0)) { dealsSource.fetchGame(any()) } // waitlisted → no per-game lookup
    }

    @Test
    fun getNotificationDetail_looks_up_art_for_games_no_longer_on_the_waitlist() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g1", "g2")
        everySuspend { accountSource.getWaitlist() } returns
            listOf(WaitlistEntry(gameId = "g1", title = "g1", artwork = GameArtwork(banner400 = "art-g1")))
        everySuspend { dealsSource.fetchGame("g2") } returns game(gameID = "g2", thumb = "art-g2")

        val games = repo().getNotificationDetail("n1").games

        assertEquals("art-g1", games.first { it.gameId == "g1" }.artwork.banner400)
        assertEquals("art-g2", games.first { it.gameId == "g2" }.artwork.banner300)
        verifySuspend(exactly(0)) { dealsSource.fetchGame("g1") }
    }

    @Test
    fun art_is_kept_on_the_device_across_restarts() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g2")
        everySuspend { dealsSource.fetchGame("g2") } returns game(gameID = "g2", thumb = "art-g2")
        repo().getNotificationDetail("n1")

        assertEquals("art-g2", repo().getNotificationDetail("n1").games.single().artwork.banner300)

        verifySuspend(exactly(1)) { dealsSource.fetchGame("g2") }
        verifySuspend(exactly(1)) { accountSource.getWaitlist() }
    }

    @Test
    fun a_first_load_of_many_notifications_downloads_the_waitlist_once() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("a", read = false), notification("b", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g2")
        everySuspend { accountSource.getWaitlist() } returns listOf("g1", "g2").map { WaitlistEntry(gameId = it, title = it, artwork = GameArtwork(banner400 = "art-$it")) }

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()

        verifySuspend(exactly(1)) { accountSource.getWaitlist() }
    }

    @Test
    fun details_resolving_in_parallel_share_one_art_lookup_per_game() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("a", read = false), notification("b", read = false))
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g2")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g2")
        everySuspend { dealsSource.fetchGame("g2") } calls { delay(100); game(gameID = "g2", thumb = "art-g2") }

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()

        verifySuspend(exactly(1)) { dealsSource.fetchGame("g2") }
    }

    @Test
    fun a_refused_art_lookup_is_not_repeated_for_every_notification_that_mentions_the_game() = runTest {
        // Sentry, 3 Dec 2026: one phone asked ITAD for the same game 25 times in 34 s while ITAD was refusing it.
        // Every unread notification naming an unfollowed game repeated the failed lookup.
        loggedIn(true)
        val ids = (1..25).map { "n$it" }
        everySuspend { accountSource.getNotifications() } returns ids.map { notification(it, read = false) }
        ids.forEach { id -> everySuspend { accountSource.getWaitlistNotificationDetail(id) } returns detail(id, "g2") }
        everySuspend { dealsSource.fetchGame("g2") } throws IllegalStateException("HTTP 429")

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()
        repo.getNotificationDetail("n1") // e.g. the list screen opening straight after the bell

        verifySuspend(exactly(1)) { dealsSource.fetchGame("g2") }
    }

    @Test
    fun a_failed_art_lookup_shows_no_art_and_is_retried_on_a_later_read() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationDetail("n1") } returns detail("n1", "g2")

        val repo = repo()
        assertEquals(GameArtwork(), repo.getNotificationDetail("n1").games.single().artwork)

        everySuspend { dealsSource.fetchGame("g2") } returns game(gameID = "g2", thumb = "art-g2")
        // Too soon: the failure is still remembered, so ITAD isn't asked again.
        assertEquals(GameArtwork(), repo.getNotificationDetail("n1").games.single().artwork)
        verifySuspend(exactly(1)) { dealsSource.fetchGame("g2") }

        now += ART_LOOKUP_RETRY_MILLIS
        assertEquals("art-g2", repo.getNotificationDetail("n1").games.single().artwork.banner300)
        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("n1") } // the detail itself is kept
    }

    @Test
    fun a_failed_waitlist_fetch_skips_per_game_lookups_and_is_not_retried_by_every_detail() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g2")
        everySuspend { accountSource.getWaitlist() } throws IllegalStateException("429")

        val repo = repo()
        repo.getNotificationDetail("a")
        repo.getNotificationDetail("b")

        verifySuspend(exactly(1)) { accountSource.getWaitlist() }
        verifySuspend(exactly(0)) { dealsSource.fetchGame(any()) } // unknown waitlist: don't look up every game

        everySuspend { accountSource.getWaitlist() } returns
            listOf(WaitlistEntry(gameId = "g1", title = "g1", artwork = GameArtwork(banner400 = "art-g1")))
        now += WAITLIST_ART_RETRY_MILLIS
        assertEquals("art-g1", repo.getNotificationDetail("a").games.single().artwork.banner400)
        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("a") }
    }

    @Test
    fun getNotificationDetail_is_empty_when_logged_out_without_calling_remote() = runTest {
        loggedIn(false)

        assertEquals(NotificationDetail("n1", emptyList()), repo().getNotificationDetail("n1"))

        verifySuspend(exactly(0)) { accountSource.getWaitlistNotificationDetail(any()) }
    }

    // --- Unread-games badge: must equal the Notifications list's "· N games" summed over unread days. ---

    @Test
    fun unread_game_count_sums_distinct_games_per_unread_day() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(
            // 12 Jun (unread): g1+g2, g2+g3, and the read entry's g4 (the row lists it too) → 4 distinct games.
            notification("a", read = false, day = "2026-06-12"),
            notification("b", read = false, day = "2026-06-12"),
            notification("c", read = true, day = "2026-06-12"),
            // 11 Jun (unread): g1 again — a different row, so it counts again → 1.
            notification("d", read = false, day = "2026-06-11"),
            // 10 Jun (all read): not an unread row → 0.
            notification("e", read = true, day = "2026-06-10"),
        )
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1", "g2")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g2", "g3")
        everySuspend { accountSource.getWaitlistNotificationDetail("c") } returns detail("c", "g4")
        everySuspend { accountSource.getWaitlistNotificationDetail("d") } returns detail("d", "g1")

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()

        assertEquals(5, repo.observeUnreadGameCount().first()) // 12 Jun: 4 + 11 Jun: 1
        verifySuspend(exactly(0)) { accountSource.getWaitlistNotificationDetail("e") } // read-only day skipped
    }

    @Test
    fun unresolved_entries_contribute_no_games_until_resolved() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(notification("a", read = false, day = "2026-06-12"))
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1", "g2")

        val repo = repo()
        repo.getNotifications()
        assertEquals(0, repo.observeUnreadGameCount().first())

        repo.getNotificationDetail("a") // e.g. the list screen resolving it
        assertEquals(2, repo.observeUnreadGameCount().first())
    }

    @Test
    fun marking_a_day_read_drops_its_games_from_the_count() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(
            notification("a", read = false, day = "2026-06-12"),
            notification("b", read = false, day = "2026-06-11"),
        )
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1", "g2")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g3")

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()
        assertEquals(3, repo.observeUnreadGameCount().first())

        repo.markRead("a")
        assertEquals(1, repo.observeUnreadGameCount().first())
    }

    @Test
    fun a_reload_keeps_resolved_games_so_the_badge_does_not_flicker_and_prunes_gone_entries() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(
            notification("a", read = false, day = "2026-06-12"),
            notification("b", read = false, day = "2026-06-11"),
        )
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } returns detail("a", "g1", "g2")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g3")

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()

        // "b" has aged out server-side.
        everySuspend { accountSource.getNotifications() } returns listOf(notification("a", read = false, day = "2026-06-12"))
        repo.getNotifications(force = true)
        assertEquals(2, repo.observeUnreadGameCount().first()) // "a" still counted without re-resolving

        repo.resolveUnreadGames()
        verifySuspend(exactly(1)) { accountSource.getWaitlistNotificationDetail("a") } // already resolved → skipped
    }

    @Test
    fun a_failing_detail_counts_no_games_for_that_entry_only() = runTest {
        loggedIn(true)
        everySuspend { accountSource.getNotifications() } returns listOf(
            notification("a", read = false, day = "2026-06-12"),
            notification("b", read = false, day = "2026-06-11"),
        )
        everySuspend { accountSource.getWaitlistNotificationDetail("a") } throws IllegalStateException("boom")
        everySuspend { accountSource.getWaitlistNotificationDetail("b") } returns detail("b", "g3")

        val repo = repo()
        repo.getNotifications()
        repo.resolveUnreadGames()

        assertEquals(1, repo.observeUnreadGameCount().first())
    }

    @Test
    fun resolveUnreadGames_is_a_no_op_when_logged_out() = runTest {
        loggedIn(false)

        repo().resolveUnreadGames()

        verifySuspend(exactly(0)) { accountSource.getWaitlistNotificationDetail(any()) }
    }

    @Test
    fun a_list_answered_before_a_mark_read_does_not_turn_it_back_to_unread() = runTest {
        loggedIn(true)
        val gate = CompletableDeferred<Unit>()
        everySuspend { accountSource.getNotifications() } returns listOf(notification("n1", read = false))
        val repo = repo()
        repo.getNotifications(force = true)

        // The refresh's answer was made before the mark, and arrives after it.
        everySuspend { accountSource.getNotifications() } calls { gate.await(); listOf(notification("n1", read = false)) }
        val refresh = async { repo.getNotifications(force = true) }
        runCurrent()
        now += 1_000
        repo.markRead("n1")
        gate.complete(Unit)

        assertTrue(refresh.await().single().read)
        assertEquals(emptyList(), repo.unreadIds())
    }

}

/** An in-memory stand-in for the device store, shared across repository instances to model a restart. */
private class FakeNotificationCacheStore : NotificationCacheStore {
    var stored: NotificationCache? = null
    override suspend fun get(): NotificationCache? = stored
    override suspend fun replace(cache: NotificationCache) {
        stored = cache
    }
    override suspend fun clear() {
        stored = null
    }
}
