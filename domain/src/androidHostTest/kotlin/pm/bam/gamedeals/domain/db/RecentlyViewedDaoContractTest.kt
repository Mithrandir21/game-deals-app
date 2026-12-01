package pm.bam.gamedeals.domain.db

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import pm.bam.gamedeals.domain.db.cache.RecentlyViewedGameEntry
import pm.bam.gamedeals.domain.db.dao.RecentlyViewedDao
import pm.bam.gamedeals.domain.repositories.recentlyviewed.FakeRecentlyViewedDao

/** The Home carousel's recently viewed games: the same checks against the repository tests' fake and the real SQL. */
@RunWith(Parameterized::class)
internal class RecentlyViewedDaoContractTest(@Suppress("unused") private val name: String, open: () -> Pair<RecentlyViewedDao, () -> Unit>) {

    private val opened = open()
    private val dao = opened.first

    @After
    fun tearDown() = opened.second()

    @Test
    fun newest_first_and_capped_to_the_limit() = runTest {
        view("a", at = 1)
        view("b", at = 3)
        view("c", at = 2)

        assertEquals(listOf("b", "c"), dao.observeRecent(limit = 2).first().map { it.gameId })
    }

    @Test
    fun viewing_a_game_again_moves_it_to_the_front_without_a_second_row() = runTest {
        view("a", at = 1)
        view("b", at = 2)
        view("a", at = 3)

        assertEquals(listOf("a", "b"), dao.observeRecent(limit = 10).first().map { it.gameId })
    }

    @Test
    fun trim_keeps_only_the_newest() = runTest {
        view("a", at = 1)
        view("b", at = 2)
        view("c", at = 3)
        dao.trimTo(keep = 2)

        assertEquals(listOf("c", "b"), dao.observeRecent(limit = 10).first().map { it.gameId })
    }

    @Test
    fun delete_and_clear_remove_rows() = runTest {
        view("a", at = 1)
        view("b", at = 2)
        dao.delete("a")
        assertEquals(listOf("b"), dao.observeRecent(limit = 10).first().map { it.gameId })

        dao.clear()
        assertEquals(emptyList<String>(), dao.observeRecent(limit = 10).first().map { it.gameId })
    }

    private suspend fun view(gameId: String, at: Long) =
        dao.upsert(RecentlyViewedGameEntry(gameId = gameId, title = "Game $gameId", boxart = null, viewedAtEpochMs = at))

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("fake", { FakeRecentlyViewedDao() to {} }),
            arrayOf("real", { testDomainDatabase().let { db -> db.getRecentlyViewedDao() to db::close } }),
        )
    }
}
