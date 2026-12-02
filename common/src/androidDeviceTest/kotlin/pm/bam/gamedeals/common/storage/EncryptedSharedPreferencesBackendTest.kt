package pm.bam.gamedeals.common.storage

import android.content.Context
import android.util.Base64
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import java.security.KeyStore

/**
 * The store that holds the ITAD and IGDB tokens, against the real Android Keystore. Its own prefs file and key aliases,
 * so it never touches the app's.
 */
@RunWith(AndroidJUnit4::class)
class EncryptedSharedPreferencesBackendTest {

    private val prefs = ApplicationProvider.getApplicationContext<Context>()
        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
    private val backend = EncryptedSharedPreferencesBackend(prefs, KEY_ALIAS)

    @After
    fun tearDown() {
        prefs.edit().clear().commit()
        KeyStore.getInstance("AndroidKeyStore").apply { load(null) }.run {
            deleteEntry(KEY_ALIAS)
            deleteEntry(OTHER_PHONE_KEY_ALIAS)
        }
    }

    @Test
    fun a_written_value_reads_back() {
        backend.writeString("token", SECRET)

        assertEquals(SECRET, backend.readString("token"))
    }

    @Test
    fun the_file_on_disk_never_holds_the_plain_value() {
        backend.writeString("token", SECRET)

        val stored = prefs.getString("token", null)!!
        assertFalse(stored.contains(SECRET))
        assertFalse(Base64.decode(stored, Base64.NO_WRAP).decodeToString().contains(SECRET))
    }

    @Test
    fun writing_the_same_value_twice_stores_different_bytes() {
        backend.writeString("token", SECRET)
        val first = prefs.getString("token", null)
        backend.writeString("token", SECRET)

        assertNotEquals(first, prefs.getString("token", null))
    }

    @Test
    fun a_copy_restored_onto_another_phone_reads_as_absent() {
        backend.writeString("token", SECRET)

        // Another phone has its own Keystore key, so the same file read there can't be decrypted.
        val otherPhone = EncryptedSharedPreferencesBackend(prefs, OTHER_PHONE_KEY_ALIAS)

        assertNull(otherPhone.readString("token"))
    }

    @Test
    fun a_tampered_value_reads_as_absent() {
        backend.writeString("token", SECRET)
        val bytes = Base64.decode(prefs.getString("token", null), Base64.NO_WRAP)
        bytes[bytes.lastIndex] = (bytes.last().toInt() xor 1).toByte()
        prefs.edit().putString("token", Base64.encodeToString(bytes, Base64.NO_WRAP)).commit()

        assertNull(backend.readString("token"))
    }

    @Test
    fun remove_deletes_the_value() {
        backend.writeString("token", SECRET)
        backend.remove("token")

        assertNull(backend.readString("token"))
        assertFalse(backend.contains("token"))
    }

    private companion object {
        const val PREFS_FILE = "encrypted_backend_test"
        const val KEY_ALIAS = "encrypted_backend_test_key"
        const val OTHER_PHONE_KEY_ALIAS = "encrypted_backend_test_other_phone_key"
        const val SECRET = "itad-access-token-0123456789"
    }
}
