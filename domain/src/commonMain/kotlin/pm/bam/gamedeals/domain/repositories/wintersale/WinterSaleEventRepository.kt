package pm.bam.gamedeals.domain.repositories.wintersale

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonPrimitive
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.storage.getNullable
import pm.bam.gamedeals.common.storage.save
import pm.bam.gamedeals.common.time.Clock
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.error
import pm.bam.gamedeals.logging.warn
import kotlin.concurrent.Volatile
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

data class WinterSaleEventPayload(val body: String, val serverDateEpochMillis: Long?)

interface WinterSaleEventSource {
    /** [testDocument] reads the developer test document instead of the real one; see [WinterSaleTestMode]. */
    suspend fun fetch(testDocument: Boolean = false): WinterSaleEventPayload
}

/**
 * One sale the guide covers, from the current-sale file. The guide was built for the 2026 Winter Sale and now serves
 * every Steam seasonal sale: the file names the sale and picks its look, so a new sale needs no release.
 *
 * [name] reads after "The" in the app's sentences ("The Spring Sale is on"); [title] heads the guide's pages.
 */
data class WinterSaleEvent(
    val id: String,
    val visibleFromEpochMillis: Long,
    val saleStartEpochMillis: Long,
    val endEpochMillis: Long,
    val title: String,
    val beforeSaleCopy: String,
    val duringSaleCopy: String,
    val name: String,
    val look: SaleLook,
)

/**
 * The sale area's colours and icon. The file names one; a name this app version doesn't know (a look added in a later
 * release) gets [Neutral], so an older app still shows the sale with the right name and dates.
 */
enum class SaleLook {
    Winter, Spring, Neutral;

    companion object {
        fun fromWire(value: String?): SaleLook = when (value) {
            "winter" -> Winter
            "spring" -> Spring
            else -> Neutral
        }
    }
}

enum class WinterSalePhase { BeforeSale, OnSale }

enum class WinterSaleHiddenReason { Disabled, BeforeVisibility, Ended, Unavailable }

sealed interface WinterSaleEventState {
    data class Available(
        val event: WinterSaleEvent,
        val phase: WinterSalePhase,
        val observedServerNowEpochMillis: Long,
        val usingCachedDocument: Boolean,
    ) : WinterSaleEventState

    data class Hidden(val reason: WinterSaleHiddenReason) : WinterSaleEventState
}

interface WinterSaleEventRepository {
    suspend fun refresh(): WinterSaleEventState

    /**
     * The sale from the last check that showed one, kept in memory only: for pages opened from the guide (a sale list)
     * that need its name and look without checking again. Null until a check in this process showed a sale.
     */
    val lastEvent: WinterSaleEvent? get() = null
}

/** Fresh check for a deep link into the guide; any failure reads as unavailable. */
suspend fun WinterSaleEventRepository.isAvailable(): Boolean = try {
    refresh() is WinterSaleEventState.Available
} catch (error: CancellationException) {
    throw error
} catch (_: Throwable) {
    false
}

internal class WinterSaleEventRepositoryImpl(
    private val source: WinterSaleEventSource,
    private val storage: Storage,
    private val clock: Clock,
    private val json: Json,
    private val logger: Logger,
    private val testMode: WinterSaleTestMode,
) : WinterSaleEventRepository {

    // One report per process: every Home open checks the document, and a bad one is the same fault each time.
    private var reportedBadDocument = false

    // One check at a time, so the document saved last is the one fetched last: an older "on" answer that arrives
    // late can't overwrite a newer "off", which the app would then show offline.
    private val refreshing = Mutex()

    @Volatile
    override var lastEvent: WinterSaleEvent? = null
        private set

    override suspend fun refresh(): WinterSaleEventState = refreshing.withLock { refreshNow() }

    private suspend fun refreshNow(): WinterSaleEventState {
        // The real and test documents keep separate caches, and a test event's ID always ends in "-test", so switching
        // never mixes them (the reminder is kept per event ID).
        val document = if (testModeOn()) TEST_DOCUMENT else REAL_DOCUMENT
        val response = try {
            withTimeoutOrNull(FETCH_TIMEOUT_MILLIS) { source.fetch(testDocument = document == TEST_DOCUMENT) }
                .also { if (it == null) warn(logger) { "Winter Sale event check timed out" } }
        } catch (error: CancellationException) {
            throw error
        } catch (t: Throwable) {
            // Offline and timeouts are downgraded to breadcrumbs by the Sentry listener; anything else is an issue.
            error(logger, t)
            null
        }

        if (response != null) {
            when (val parsed = parse(response.body, document)) {
                ParsedDocument.Disabled -> {
                    persist(document, CachedDocument(response.body, response.serverDateEpochMillis, clock.nowMillis()))
                    return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Disabled)
                }
                is ParsedDocument.Enabled -> {
                    val serverNow = response.serverDateEpochMillis
                    if (serverNow != null) {
                        persist(document, CachedDocument(response.body, serverNow, clock.nowMillis()))
                        return stateAt(parsed.event, serverNow, usingCache = false)
                    }
                    reportBadDocument("Winter Sale event response has no usable Date header")
                }
                ParsedDocument.Invalid -> reportBadDocument("Winter Sale event document is invalid")
            }
        }

        return cachedState(document)
    }

    private suspend fun testModeOn(): Boolean = try {
        testMode.isOn()
    } catch (error: CancellationException) {
        throw error
    } catch (t: Throwable) {
        error(logger, t)
        false
    }

    private suspend fun cachedState(document: Document): WinterSaleEventState {
        val cached = try {
            storage.getNullable<CachedDocument>(document.cacheKey)
        } catch (error: CancellationException) {
            throw error
        } catch (t: Throwable) {
            error(logger, t)
            null
        } ?: return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Unavailable)

        val parsed = parse(cached.body, document)
        if (parsed == ParsedDocument.Disabled) return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Disabled)
        if (parsed !is ParsedDocument.Enabled) return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Unavailable)

        val deviceNow = clock.nowMillis()
        if (deviceNow < cached.deviceFetchedAtEpochMillis) return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Unavailable)
        val elapsed = deviceNow - cached.deviceFetchedAtEpochMillis
        val serverDate = cached.serverDateEpochMillis
        if (elapsed < 0 || elapsed >= CACHE_LIFETIME_MILLIS || serverDate == null || serverDate > Long.MAX_VALUE - elapsed) {
            return WinterSaleEventState.Hidden(WinterSaleHiddenReason.Unavailable)
        }
        return stateAt(parsed.event, serverDate + elapsed, usingCache = true)
    }

    private suspend fun persist(document: Document, cached: CachedDocument) {
        try {
            if (storage.save(document.cacheKey, cached)) return
            warn(logger) { "Winter Sale event document could not be cached" }
        } catch (error: CancellationException) {
            throw error
        } catch (t: Throwable) {
            error(logger, t)
        }
        if (parse(cached.body, document) == ParsedDocument.Disabled) {
            try {
                storage.remove(document.cacheKey)
            } catch (error: CancellationException) {
                throw error
            } catch (t: Throwable) {
                error(logger, t)
            }
        }
    }

    private fun reportBadDocument(message: String) {
        if (reportedBadDocument) return
        reportedBadDocument = true
        error(logger) { message }
    }

    private fun stateAt(event: WinterSaleEvent, serverNow: Long, usingCache: Boolean): WinterSaleEventState = when {
        serverNow < event.visibleFromEpochMillis -> WinterSaleEventState.Hidden(WinterSaleHiddenReason.BeforeVisibility)
        serverNow >= event.endEpochMillis -> WinterSaleEventState.Hidden(WinterSaleHiddenReason.Ended)
        else -> WinterSaleEventState.Available(
            event = event,
            phase = if (serverNow < event.saleStartEpochMillis) WinterSalePhase.BeforeSale else WinterSalePhase.OnSale,
            observedServerNowEpochMillis = serverNow,
            usingCachedDocument = usingCache,
        ).also { lastEvent = event }
    }

    @OptIn(ExperimentalTime::class)
    private fun parse(body: String, document: Document): ParsedDocument {
        val root = runCatching { json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return ParsedDocument.Invalid
        if (runCatching { root["enabled"]?.jsonPrimitive?.booleanOrNull }.getOrNull() == false) return ParsedDocument.Disabled
        val wire = runCatching { json.decodeFromJsonElement(WinterSaleEventWire.serializer(), root) }.getOrNull() ?: return ParsedDocument.Invalid
        if (!wire.enabled || wire.schemaVersion != SCHEMA_VERSION || !EVENT_ID.matches(wire.eventId)) return ParsedDocument.Invalid
        if (wire.eventId.endsWith(TEST_ID_SUFFIX) != document.test) return ParsedDocument.Invalid
        if (wire.name.isBlank() || wire.name.length > MAX_NAME_CHARS) return ParsedDocument.Invalid
        if (wire.copy.title.isBlank() || wire.copy.beforeSale.isBlank() || wire.copy.duringSale.isBlank()) return ParsedDocument.Invalid
        val visibleFrom = runCatching { Instant.parse(wire.visibleFrom).toEpochMilliseconds() }.getOrNull() ?: return ParsedDocument.Invalid
        val saleStart = runCatching { Instant.parse(wire.saleStart).toEpochMilliseconds() }.getOrNull() ?: return ParsedDocument.Invalid
        val end = runCatching { Instant.parse(wire.end).toEpochMilliseconds() }.getOrNull() ?: return ParsedDocument.Invalid
        if (visibleFrom >= saleStart || saleStart >= end) return ParsedDocument.Invalid
        return ParsedDocument.Enabled(
            WinterSaleEvent(
                id = wire.eventId,
                visibleFromEpochMillis = visibleFrom,
                saleStartEpochMillis = saleStart,
                endEpochMillis = end,
                title = wire.copy.title,
                beforeSaleCopy = wire.copy.beforeSale,
                duringSaleCopy = wire.copy.duringSale,
                name = wire.name.trim(),
                look = SaleLook.fromWire(wire.look),
            ),
        )
    }

    private sealed interface ParsedDocument {
        data class Enabled(val event: WinterSaleEvent) : ParsedDocument
        data object Disabled : ParsedDocument
        data object Invalid : ParsedDocument
    }

    private data class Document(val test: Boolean, val cacheKey: String)

    private companion object {
        // The current-sale file (schema 2). Apps before it read the 2026 Winter Sale's own file; their cache keys
        // ("winter_sale_event_document_v1") are left alone, so nothing here reads a winter copy as the current sale.
        val REAL_DOCUMENT = Document(test = false, cacheKey = "sale_event_document_v1")
        val TEST_DOCUMENT = Document(test = true, cacheKey = "sale_event_test_document_v1")
        const val SCHEMA_VERSION = 2
        const val TEST_ID_SUFFIX = "-test"
        const val MAX_NAME_CHARS = 40
        val EVENT_ID = Regex("[a-z0-9]+(-[a-z0-9]+)*")
        const val FETCH_TIMEOUT_MILLIS = 2_000L
        const val CACHE_LIFETIME_MILLIS = 12L * 60 * 60 * 1_000
    }
}

@Serializable
private data class CachedDocument(val body: String, val serverDateEpochMillis: Long?, val deviceFetchedAtEpochMillis: Long)

@Serializable
private data class WinterSaleEventWire(
    val schemaVersion: Int,
    val eventId: String,
    val enabled: Boolean,
    val visibleFrom: String,
    val saleStart: String,
    val end: String,
    val name: String,
    val look: String? = null,
    val copy: WinterSaleEventCopyWire,
)

@Serializable
private data class WinterSaleEventCopyWire(val title: String, val beforeSale: String, val duringSale: String)
