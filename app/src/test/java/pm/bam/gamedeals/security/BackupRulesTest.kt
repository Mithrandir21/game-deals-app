package pm.bam.gamedeals.security

import org.junit.Assert.assertEquals
import org.junit.Test
import org.w3c.dom.Document
import org.w3c.dom.Element
import pm.bam.gamedeals.common.di.AndroidStorageFiles
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Backups carry the settings store and nothing else. The sign-in store is encrypted with a Keystore key that never
 * leaves the phone, so a restored copy can't be read; without rules, Android backed up every file, that one included.
 * Each rule set lists exactly what it includes, so a new file isn't backed up until it's added here on purpose.
 */
class BackupRulesTest {

    private val settingsOnly = listOf("sharedpref" to "${AndroidStorageFiles.SETTINGS}.xml")

    @Test
    fun the_manifest_uses_both_rule_files() {
        val application = parse("src/main/AndroidManifest.xml").getElementsByTagName("application").item(0) as Element

        assertEquals("@xml/backup_rules", application.getAttributeNS(ANDROID_NS, "fullBackupContent"))
        assertEquals("@xml/data_extraction_rules", application.getAttributeNS(ANDROID_NS, "dataExtractionRules"))
    }

    @Test
    fun android_11_and_older_back_up_only_the_settings_store() {
        val rules = parse("src/main/res/xml/backup_rules.xml").documentElement

        assertEquals(settingsOnly, rules.includes())
    }

    @Test
    fun cloud_backups_and_phone_transfers_carry_only_the_settings_store() {
        val rules = parse("src/main/res/xml/data_extraction_rules.xml")

        listOf("cloud-backup", "device-transfer").forEach { section ->
            val element = rules.getElementsByTagName(section).item(0) as Element?
            assertEquals("$section must exist and include only the settings store", settingsOnly, element?.includes())
        }
    }

    /** The `domain`/`path` of each `include` directly under this element. */
    private fun Element.includes(): List<Pair<String, String>> {
        val includes = getElementsByTagName("include")
        return (0 until includes.length)
            .map { includes.item(it) as Element }
            .map { it.getAttribute("domain") to it.getAttribute("path") }
    }

    private fun parse(path: String): Document =
        DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder().parse(File(path))

    private companion object {
        const val ANDROID_NS = "http://schemas.android.com/apk/res/android"
    }
}
