package pm.bam.gamedeals.common.ui.platform

import androidx.compose.ui.platform.UriHandler
import kotlin.test.Test
import kotlin.test.assertEquals

class UriHandlersTest {

    @Test
    fun a_link_nothing_can_open_does_not_crash_the_tap() {
        // What Compose's Android handler does when no app can open the link.
        val noBrowser = object : UriHandler {
            override fun openUri(uri: String) = throw IllegalArgumentException("Can't open $uri.")
        }
        noBrowser.openUriIfPossible("https://example.com")
    }

    @Test
    fun a_link_is_opened_when_something_can() {
        val opened = mutableListOf<String>()
        val browser = object : UriHandler {
            override fun openUri(uri: String) {
                opened += uri
            }
        }
        browser.openUriIfPossible("https://example.com")
        assertEquals(listOf("https://example.com"), opened)
    }
}
