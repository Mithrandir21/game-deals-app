package pm.bam.gamedeals.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * The app refuses plain HTTP. Without a network security config, Android falls back to the manifest's
 * `usesCleartextTraffic`, which the project template had set to true, so release builds accepted HTTP to any host
 * while debug builds (which have a config) didn't. The release config is the main one; debug replaces it only to
 * reach a local Worker during event rehearsals.
 */
class NetworkSecurityConfigTest {

    @Test
    fun the_app_uses_the_network_security_config_and_never_the_cleartext_flag() {
        val application = parse("src/main/AndroidManifest.xml").getElementsByTagName("application").item(0) as Element

        assertEquals("@xml/network_security_config", application.getAttributeNS(ANDROID_NS, "networkSecurityConfig"))
        assertNotEquals("true", application.getAttributeNS(ANDROID_NS, "usesCleartextTraffic"))
    }

    @Test
    fun release_refuses_plain_http_to_every_host() {
        val config = parse("src/main/res/xml/network_security_config.xml")
        val base = config.getElementsByTagName("base-config").item(0) as Element

        assertEquals("false", base.getAttribute("cleartextTrafficPermitted"))
        assertEquals(emptyList<String>(), config.cleartextDomains())
    }

    @Test
    fun debug_allows_plain_http_only_to_the_local_worker() {
        val config = parse("src/debug/res/xml/network_security_config.xml")
        val bases = config.getElementsByTagName("base-config")

        assertTrue(
            "debug must not permit cleartext by default",
            (0 until bases.length).none { (bases.item(it) as Element).getAttribute("cleartextTrafficPermitted") == "true" },
        )
        assertEquals(listOf("127.0.0.1"), config.cleartextDomains())
    }

    private fun parse(path: String): Document =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))

    /** Every domain inside a `domain-config` that permits cleartext. */
    private fun Document.cleartextDomains(): List<String> {
        val configs = getElementsByTagName("domain-config")
        return (0 until configs.length)
            .map { configs.item(it) as Element }
            .filter { it.getAttribute("cleartextTrafficPermitted") == "true" }
            .flatMap { config ->
                val domains = config.getElementsByTagName("domain")
                (0 until domains.length).map { domains.item(it).textContent.trim() }
            }
    }

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
