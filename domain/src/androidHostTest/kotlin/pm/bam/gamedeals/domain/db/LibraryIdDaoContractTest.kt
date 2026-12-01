package pm.bam.gamedeals.domain.db

import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import pm.bam.gamedeals.domain.db.cache.CollectionGameIdEntry
import pm.bam.gamedeals.domain.db.cache.IgnoredGameIdEntry
import pm.bam.gamedeals.domain.db.cache.WaitlistGameIdEntry
import pm.bam.gamedeals.domain.db.dao.CollectionDao
import pm.bam.gamedeals.domain.db.dao.IgnoredDao
import pm.bam.gamedeals.domain.db.dao.WaitlistDao
import pm.bam.gamedeals.domain.repositories.collection.FakeCollectionDao
import pm.bam.gamedeals.domain.repositories.ignored.FakeIgnoredDao
import pm.bam.gamedeals.domain.repositories.waitlist.FakeWaitlistDao

/**
 * The waitlist, collection and ignored id sets decide which games show as waitlisted or owned and which are hidden.
 * Their repository tests use hand-made fake DAOs, so the same checks run here against each fake and the real database:
 * a fake that drifts from the SQL fails here instead of letting those tests pass on behaviour the app doesn't have.
 */
@RunWith(Parameterized::class)
class LibraryIdDaoContractTest(@Suppress("unused") private val name: String, open: () -> Opened) {

    private val opened = open()
    private val ids = opened.ids

    @After
    fun tearDown() = opened.close()

    @Test
    fun added_ids_are_contained_and_others_are_not() = runTest {
        ids.add("a")

        assertTrue(ids.contains("a"))
        assertFalse(ids.contains("b"))
    }

    @Test
    fun adding_an_id_twice_keeps_one_row() = runTest {
        ids.add("a")
        ids.add("a")

        assertEquals(listOf("a"), ids.observe().first())
    }

    @Test
    fun delete_removes_only_that_id() = runTest {
        ids.add("a")
        ids.add("b")
        ids.delete("a")

        assertEquals(listOf("b"), ids.observe().first())
    }

    @Test
    fun replace_all_drops_ids_missing_from_the_new_list() = runTest {
        ids.add("old")
        ids.add("kept")
        ids.replaceAll(listOf("kept", "new"))

        assertEquals(listOf("kept", "new"), ids.observe().first())
    }

    @Test
    fun clear_empties_the_set() = runTest {
        ids.add("a")
        ids.clear()

        assertEquals(emptyList<String>(), ids.observe().first())
    }

    @Test
    fun observers_see_each_change() = runTest {
        val updates: ReceiveChannel<List<String>> = ids.observe().produceIn(backgroundScope)
        assertEquals(emptyList<String>(), updates.receive())

        ids.add("a")
        assertEquals(listOf("a"), updates.receive())

        ids.delete("a")
        assertEquals(emptyList<String>(), updates.receive())
    }

    /** The one shape the three id-set DAOs share. */
    class IdSet(
        val add: suspend (String) -> Unit,
        val contains: suspend (String) -> Boolean,
        val delete: suspend (String) -> Unit,
        val clear: suspend () -> Unit,
        val replaceAll: suspend (List<String>) -> Unit,
        /** Sorted, so the order rows come back in doesn't matter. */
        val observe: () -> Flow<List<String>>,
    )

    class Opened(val ids: IdSet, val close: () -> Unit = {})

    companion object {
        private fun WaitlistDao.asIdSet() = IdSet(
            add = { add(WaitlistGameIdEntry(it)) }, contains = { contains(it) }, delete = { delete(it) },
            clear = { clear() }, replaceAll = { replaceAll(it) },
            observe = { observeAll().map { rows -> rows.map { it.gameId }.sorted() } },
        )

        private fun CollectionDao.asIdSet() = IdSet(
            add = { add(CollectionGameIdEntry(it)) }, contains = { contains(it) }, delete = { delete(it) },
            clear = { clear() }, replaceAll = { replaceAll(it) },
            observe = { observeAll().map { rows -> rows.map { it.gameId }.sorted() } },
        )

        private fun IgnoredDao.asIdSet() = IdSet(
            add = { add(IgnoredGameIdEntry(it)) }, contains = { contains(it) }, delete = { delete(it) },
            clear = { clear() }, replaceAll = { replaceAll(it) },
            observe = { observeAll().map { rows -> rows.map { it.gameId }.sorted() } },
        )

        private fun real(ids: (DomainDatabase) -> IdSet): () -> Opened = {
            val db = testDomainDatabase()
            Opened(ids(db), db::close)
        }

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("waitlist, fake", { Opened(FakeWaitlistDao().asIdSet()) }),
            arrayOf("waitlist, real", real { it.getWaitlistDao().asIdSet() }),
            arrayOf("collection, fake", { Opened(FakeCollectionDao().asIdSet()) }),
            arrayOf("collection, real", real { it.getCollectionDao().asIdSet() }),
            arrayOf("ignored, fake", { Opened(FakeIgnoredDao().asIdSet()) }),
            arrayOf("ignored, real", real { it.getIgnoredDao().asIdSet() }),
        )
    }
}
