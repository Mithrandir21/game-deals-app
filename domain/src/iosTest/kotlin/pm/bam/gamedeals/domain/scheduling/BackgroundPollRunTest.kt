package pm.bam.gamedeals.domain.scheduling

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundPollRunTest {

    private val events = mutableListOf<String>()
    private val completions = mutableListOf<Boolean>()
    private lateinit var job: Job

    @Test
    fun opted_out_it_neither_polls_nor_rearms_and_completes_successfully() = runTest {
        start(optedIn = false)

        assertEquals(emptyList(), events)
        assertEquals(listOf(true), completions)
    }

    @Test
    fun opted_in_it_rearms_before_polling_and_completes_successfully_once() = runTest {
        start(optedIn = true)

        assertEquals(listOf("reschedule", "poll"), events)
        assertEquals(listOf(true), completions)
    }

    @Test
    fun a_failed_poll_is_logged_and_completes_unsuccessfully() = runTest {
        start(optedIn = true, poll = { error("ITAD down") })

        assertEquals(listOf("reschedule", "failure: ITAD down"), events)
        assertEquals(listOf(false), completions)
    }

    @Test
    fun a_failed_opt_in_read_completes_unsuccessfully_without_polling() = runTest {
        start(optedIn = { error("storage") })

        assertEquals(listOf("failure: storage"), events)
        assertEquals(listOf(false), completions)
    }

    @Test
    fun an_expired_run_completes_unsuccessfully_once_and_keeps_the_next_run_scheduled() = runTest {
        start(optedIn = true, poll = { awaitCancellation() })
        assertEquals(emptyList(), completions)

        job.cancel()
        runCurrent()

        assertEquals(listOf("reschedule"), events)
        assertEquals(listOf(false), completions)
    }

    private fun TestScope.start(optedIn: Boolean, poll: suspend () -> Unit = { events += "poll" }) = start(optedIn = { optedIn }, poll = poll)

    private fun TestScope.start(optedIn: suspend () -> Boolean, poll: suspend () -> Unit = { events += "poll" }) {
        job = BackgroundPollRun(
            optedIn = optedIn,
            reschedule = { events += "reschedule" },
            poll = poll,
            onFailure = { events += "failure: ${it.message}" },
        ).launchIn(backgroundScope) { completions += it }
        runCurrent()
    }
}
