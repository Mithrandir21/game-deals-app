package pm.bam.gamedeals.domain.repositories.cache

import kotlinx.coroutines.CancellationException

/**
 * Runs a write to an optional read-cache. When it fails (a full disk, a database error) the data that was just fetched
 * is still used, so a broken cache costs a fetch next time instead of an error on screen. Cancellation still stops it.
 */
internal inline fun writeCacheBestEffort(write: () -> Unit) {
    try {
        write()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        // The cache is optional; the caller already holds the fresh data.
    }
}
