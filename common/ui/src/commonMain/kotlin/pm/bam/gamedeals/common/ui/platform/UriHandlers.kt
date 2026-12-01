package pm.bam.gamedeals.common.ui.platform

import androidx.compose.ui.platform.UriHandler

/**
 * Opens [uri] in another app, or does nothing when the device has none that can (no browser, or one disabled by a
 * work profile). Compose's Android handler throws in that case, which would crash the tap.
 */
fun UriHandler.openUriIfPossible(uri: String) {
    try {
        openUri(uri)
    } catch (_: IllegalArgumentException) {
        // Nothing can open it; the tap does nothing rather than crash.
    }
}
