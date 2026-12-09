package pm.bam.gamedeals.common.ui.share

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/**
 * Keeps a captured image that failed a check, in the app's files folder, which Test Lab runs pull back
 * (run_test_lab.sh). Found in Test Lab: a Fujitsu F-01L on Android 8.1 shared see-through images that nothing in the log
 * explained, so the picture itself is the evidence.
 */
internal fun keepForLab(name: String, image: Bitmap) {
    runCatching {
        val folder = File(InstrumentationRegistry.getInstrumentation().targetContext.getExternalFilesDir(null), "share-images")
        folder.mkdirs()
        File(folder, "$name.png").outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
