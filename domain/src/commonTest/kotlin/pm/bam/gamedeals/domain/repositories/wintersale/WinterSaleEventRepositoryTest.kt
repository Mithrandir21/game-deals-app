package pm.bam.gamedeals.domain.repositories.wintersale

import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerializationStrategy
import kotlinx.serialization.json.Json
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.logging.LogLevel
import pm.bam.gamedeals.testing.RecordingLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class)
class WinterSaleEventRepositoryTest {
    private var deviceNow = millis("2026-12-10T12:00:00Z")
    private val storage = MemoryStorage()
    private val source = FakeSource(WinterSaleEventPayload(ENABLED, deviceNow))
    private val logger = RecordingLogger()
    private val testMode = FakeTestMode()
    private fun repository() = WinterSaleEventRepositoryImpl(source, storage, Clock { deviceNow }, Json { ignoreUnknownKeys = true }, logger, testMode)

    @Test
    fun test_mode_reads_the_test_document_with_its_own_event_id() = runTest {
        testMode.on = true
        source.testResponse = WinterSaleEventPayload(ENABLED.replace("steam-winter-2026", "steam-winter-2026-test"), deviceNow)

        val state = repository().refresh() as WinterSaleEventState.Available

        assertEquals("steam-winter-2026-test", state.event.id)
        assertEquals(listOf(true), source.requests)
    }

    @Test
    fun test_mode_rejects_a_real_document_and_the_real_check_rejects_a_test_one() = runTest {
        testMode.on = true
        source.testResponse = WinterSaleEventPayload(ENABLED, deviceNow)
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)

        testMode.on = false
        source.response = WinterSaleEventPayload(ENABLED.replace("steam-winter-2026", "steam-winter-2026-test"), deviceNow)
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun switching_documents_never_falls_back_to_the_other_documents_cache() = runTest {
        repository().refresh()
        testMode.on = true
        source.fail = true

        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
        testMode.on = false
        assertEquals("steam-winter-2026", (repository().refresh() as WinterSaleEventState.Available).event.id)
    }

    @Test
    fun server_date_controls_visibility_and_sale_phase() = runTest {
        deviceNow = millis("2030-01-01T00:00:00Z")
        source.response = WinterSaleEventPayload(ENABLED, millis("2026-12-09T23:59:59Z"))
        assertEquals(WinterSaleHiddenReason.BeforeVisibility, (repository().refresh() as WinterSaleEventState.Hidden).reason)

        source.response = WinterSaleEventPayload(ENABLED, millis("2026-12-17T17:59:59Z"))
        assertEquals(WinterSalePhase.BeforeSale, (repository().refresh() as WinterSaleEventState.Available).phase)

        source.response = WinterSaleEventPayload(ENABLED, millis("2026-12-17T18:00:00Z"))
        assertEquals(WinterSalePhase.OnSale, (repository().refresh() as WinterSaleEventState.Available).phase)

        source.response = WinterSaleEventPayload(ENABLED, millis("2027-01-04T18:00:00Z"))
        assertEquals(WinterSaleHiddenReason.Ended, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun offline_restart_uses_enabled_document_for_less_than_twelve_hours() = runTest {
        repository().refresh()
        source.fail = true
        deviceNow += 11 * HOUR

        val cached = repository().refresh() as WinterSaleEventState.Available
        assertTrue(cached.usingCachedDocument)
        assertEquals(WinterSalePhase.BeforeSale, cached.phase)

        deviceNow += HOUR
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun backward_device_clock_fails_closed() = runTest {
        repository().refresh()
        source.fail = true
        deviceNow -= 1

        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun offline_cache_hides_the_guide_after_event_end() = runTest {
        deviceNow = millis("2027-01-04T17:59:00Z")
        source.response = WinterSaleEventPayload(ENABLED, deviceNow)
        repository().refresh()
        source.fail = true
        deviceNow += 60_000

        assertEquals(WinterSaleHiddenReason.Ended, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun fetched_disabled_document_overrides_cache_and_survives_offline_restart() = runTest {
        repository().refresh()
        source.response = WinterSaleEventPayload("""{"enabled":false}""", null)

        assertEquals(WinterSaleHiddenReason.Disabled, (repository().refresh() as WinterSaleEventState.Hidden).reason)
        source.fail = true
        assertEquals(WinterSaleHiddenReason.Disabled, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun malformed_or_unsupported_document_never_crashes_and_can_use_recent_cache() = runTest {
        source.response = WinterSaleEventPayload("not JSON", deviceNow)
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)

        source.response = WinterSaleEventPayload(ENABLED, deviceNow)
        repository().refresh()
        source.response = WinterSaleEventPayload(ENABLED.replace("\"schemaVersion\":2", "\"schemaVersion\":3"), deviceNow)
        assertTrue((repository().refresh() as WinterSaleEventState.Available).usingCachedDocument)
    }

    @Test
    fun missing_server_date_does_not_create_a_new_enabled_cache() = runTest {
        source.response = WinterSaleEventPayload(ENABLED, null)
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
        assertFalse(storage.containsKey("sale_event_document_v1"))
    }

    @Test
    fun cold_fetch_times_out_without_showing_the_guide() = runTest {
        source.delayMillis = 3_000

        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)
    }

    @Test
    fun old_extra_fields_are_tolerated() = runTest {
        source.response = WinterSaleEventPayload(ENABLED.replace("\"enabled\":true,", "\"enabled\":true,\"handPicks\":[\"unused\"],"), deviceNow)
        assertEquals(WinterSalePhase.BeforeSale, (repository().refresh() as WinterSaleEventState.Available).phase)
    }

    @Test
    fun a_bad_document_is_reported_once_per_process_and_a_disabled_one_not_at_all() = runTest {
        val repository = repository()
        source.response = WinterSaleEventPayload("<html>redirect</html>", deviceNow)
        repository.refresh()
        repository.refresh()
        source.response = WinterSaleEventPayload(ENABLED, null)
        repository.refresh()
        assertEquals(listOf("Winter Sale event document is invalid"), logger.at(LogLevel.ERROR).map { it.message })

        logger.entries.clear()
        source.response = WinterSaleEventPayload("""{"enabled":false}""", deviceNow)
        repository().refresh()
        assertTrue(logger.entries.isEmpty())
    }

    @Test
    fun a_late_older_on_answer_does_not_overwrite_a_newer_off() = runTest {
        val answers = ArrayDeque(listOf(
            500L to WinterSaleEventPayload(ENABLED, deviceNow),
            0L to WinterSaleEventPayload("""{"enabled":false}""", deviceNow),
        ))
        val slowFirst = object : WinterSaleEventSource {
            override suspend fun fetch(testDocument: Boolean): WinterSaleEventPayload {
                val (wait, answer) = answers.removeFirst()
                delay(wait)
                return answer
            }
        }
        val repository = WinterSaleEventRepositoryImpl(slowFirst, storage, Clock { deviceNow }, Json { ignoreUnknownKeys = true }, logger, testMode)

        val older = async { repository.refresh() }
        runCurrent()
        val newer = async { repository.refresh() }
        older.await()
        newer.await()

        source.fail = true
        assertTrue(repository().refresh() is WinterSaleEventState.Hidden, "offline, the app shows the newer off")
    }

    @Test
    fun fetch_failures_and_timeouts_are_logged() = runTest {
        source.fail = true
        repository().refresh()
        assertEquals("offline", logger.at(LogLevel.ERROR).single().throwable?.message)

        source.fail = false
        source.delayMillis = 3_000
        repository().refresh()
        assertEquals(listOf("Winter Sale event check timed out"), logger.at(LogLevel.WARN).map { it.message })
    }

    @Test
    fun a_sale_brings_its_own_name_and_look() = runTest {
        source.response = WinterSaleEventPayload(SPRING, millis("2027-03-12T12:00:00Z"))

        val event = (repository().refresh() as WinterSaleEventState.Available).event

        assertEquals("steam-spring-2027", event.id)
        assertEquals("Spring Sale", event.name)
        assertEquals(SaleLook.Spring, event.look)
        assertEquals("Spring Sale guide", event.title)
    }

    @Test
    fun a_look_this_version_does_not_know_or_none_at_all_reads_as_neutral() = runTest {
        source.response = WinterSaleEventPayload(SPRING.replace("\"look\":\"spring\"", "\"look\":\"summer\""), millis("2027-03-12T12:00:00Z"))
        assertEquals(SaleLook.Neutral, (repository().refresh() as WinterSaleEventState.Available).event.look)

        source.response = WinterSaleEventPayload(SPRING.replace("\"look\":\"spring\",", ""), millis("2027-03-12T12:00:00Z"))
        assertEquals(SaleLook.Neutral, (repository().refresh() as WinterSaleEventState.Available).event.look)
    }

    @Test
    fun a_sale_needs_a_name_and_a_well_formed_event_id() = runTest {
        deviceNow = millis("2027-03-12T12:00:00Z")
        val broken = listOf(
            SPRING.replace("\"name\":\"Spring Sale\",", ""),
            SPRING.replace("\"name\":\"Spring Sale\"", "\"name\":\"  \""),
            SPRING.replace("\"name\":\"Spring Sale\"", "\"name\":\"${"x".repeat(41)}\""),
            SPRING.replace("steam-spring-2027", "Steam Spring 2027"),
            SPRING.replace("steam-spring-2027", ""),
        )
        for (body in broken) {
            source.response = WinterSaleEventPayload(body, deviceNow)
            assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason, body)
        }
    }

    @Test
    fun the_old_winter_file_and_its_saved_copy_are_not_the_current_sale() = runTest {
        // The 2026 Winter Sale's own file (schema 1, no name) is what older apps read; this app never takes it as a sale.
        source.response = WinterSaleEventPayload(WINTER_2026, deviceNow)
        assertEquals(WinterSaleHiddenReason.Unavailable, (repository().refresh() as WinterSaleEventState.Hidden).reason)

        // The current sale is saved under its own key, so the winter copy an older version left on this phone is never
        // read back as the current sale when offline.
        source.response = WinterSaleEventPayload(ENABLED, deviceNow)
        repository().refresh()
        assertTrue(storage.containsKey("sale_event_document_v1"))
        assertFalse(storage.containsKey("winter_sale_event_document_v1"))
    }

    @Test
    fun the_last_shown_sale_is_kept_for_pages_opened_from_the_guide() = runTest {
        val repository = repository()
        assertEquals(null, repository.lastEvent)

        source.response = WinterSaleEventPayload(SPRING, millis("2027-03-12T12:00:00Z"))
        repository.refresh()
        assertEquals("Spring Sale", repository.lastEvent?.name)

        // A later failed check doesn't forget it: a list page opened from the hub still knows which sale it belongs to.
        source.fail = true
        repository.refresh()
        assertEquals("Spring Sale", repository.lastEvent?.name)
    }

    private fun millis(value: String) = Instant.parse(value).toEpochMilliseconds()

    private companion object {
        const val HOUR = 60L * 60 * 1_000
        val ENABLED = """
            {"schemaVersion":2,"eventId":"steam-winter-2026","enabled":true,
            "visibleFrom":"2026-12-10T00:00:00Z","saleStart":"2026-12-17T18:00:00Z",
            "end":"2027-01-04T18:00:00Z","name":"Winter Sale","look":"winter",
            "copy":{"title":"Winter Sale guide","beforeSale":"Soon","duringSale":"Now"}}
        """.trimIndent()
        val SPRING = """
            {"schemaVersion":2,"eventId":"steam-spring-2027","enabled":true,
            "visibleFrom":"2027-03-11T00:00:00Z","saleStart":"2027-03-18T17:00:00Z",
            "end":"2027-03-25T17:00:00Z","name":"Spring Sale","look":"spring",
            "copy":{"title":"Spring Sale guide","beforeSale":"Soon","duringSale":"Now"}}
        """.trimIndent()

        /** The file apps before the reusable guide read, as it was live in December 2026. */
        val WINTER_2026 = """
            {"schemaVersion":1,"eventId":"steam-winter-2026","enabled":true,
            "visibleFrom":"2026-12-10T00:00:00Z","saleStart":"2026-12-17T18:00:00Z",
            "end":"2027-01-04T18:00:00Z","copy":{"title":"Winter Sale guide","beforeSale":"Soon","duringSale":"Now"}}
        """.trimIndent()
    }
}

private class FakeSource(var response: WinterSaleEventPayload) : WinterSaleEventSource {
    var testResponse: WinterSaleEventPayload? = null
    var fail = false
    var delayMillis = 0L
    val requests = mutableListOf<Boolean>()
    override suspend fun fetch(testDocument: Boolean): WinterSaleEventPayload {
        requests += testDocument
        delay(delayMillis)
        if (fail) error("offline")
        return if (testDocument) testResponse ?: error("no test document") else response
    }
}

private class FakeTestMode : WinterSaleTestMode {
    var on = false
    override fun observe() = kotlinx.coroutines.flow.flowOf(on)
    override suspend fun isOn() = on
    override suspend fun set(on: Boolean) { this.on = on }
}

private class MemoryStorage : Storage {
    private val values = mutableMapOf<String, Any>()

    override suspend fun <T : Any> get(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T =
        getNullable(storageKey, deserializationStrategy, defaultValue) ?: error("Missing $storageKey")

    @Suppress("UNCHECKED_CAST")
    override suspend fun <T : Any> getNullable(storageKey: String, deserializationStrategy: DeserializationStrategy<T>, defaultValue: T?): T? =
        values[storageKey] as? T ?: defaultValue

    override suspend fun <T : Any> save(storageKey: String, data: T, serializationStrategy: SerializationStrategy<T>, overwrite: Boolean): Boolean {
        values[storageKey] = data
        return true
    }

    override suspend fun containsKey(storageKey: String): Boolean = storageKey in values
    override suspend fun remove(storageKey: String): Boolean = values.remove(storageKey) != null
}
