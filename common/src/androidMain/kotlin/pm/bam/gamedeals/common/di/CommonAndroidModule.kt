package pm.bam.gamedeals.common.di

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import pm.bam.gamedeals.common.storage.EncryptedSharedPreferencesBackend
import pm.bam.gamedeals.common.storage.SharedPreferencesBackend
import pm.bam.gamedeals.common.storage.Storage
import pm.bam.gamedeals.common.storage.StorageImpl

val commonAndroidModule = module {
    single<SharedPreferences>(SETTINGS_QUALIFIER) {
        androidContext().getSharedPreferences(AndroidStorageFiles.SETTINGS, Context.MODE_PRIVATE)
    }
    single<Storage>(SETTINGS_QUALIFIER) {
        StorageImpl(get(), SharedPreferencesBackend(get(SETTINGS_QUALIFIER)), Dispatchers.IO)
    }

    // Encrypted-at-rest store (Android Keystore AES/GCM) for secrets like the ITAD auth token (#239).
    // Separate prefs file from the settings store so a clear/migration of one never touches the other.
    single<SharedPreferences>(SECURE_QUALIFIER) {
        androidContext().getSharedPreferences(AndroidStorageFiles.SECURE, Context.MODE_PRIVATE)
    }
    single<Storage>(SECURE_QUALIFIER) {
        StorageImpl(get(), EncryptedSharedPreferencesBackend(get(SECURE_QUALIFIER)), Dispatchers.IO)
    }
}

/**
 * The SharedPreferences files behind the two stores. The app's backup rules name them, so they live here rather than as
 * literals: only [SETTINGS] is backed up. [SECURE] is encrypted with a Keystore key that never leaves the phone, so a
 * restored copy could never be read; leaving it out means a restored app starts plainly signed out.
 */
object AndroidStorageFiles {
    const val SETTINGS = "gamedeals_common_storage"
    const val SECURE = "gamedeals_secure_storage"
}
