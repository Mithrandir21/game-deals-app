package pm.bam.gamedeals.common.ui.share

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.media.Image
import android.media.ImageReader
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal actual fun ImageBitmap.encodePng(): ByteArray {
    val bitmap = asAndroidBitmap().let {
        // A captured layer can come back as a GPU-only HARDWARE bitmap; copy it into memory before encoding.
        if (it.config == Bitmap.Config.HARDWARE) it.copy(Bitmap.Config.ARGB_8888, false) else it
    } ?: return ByteArray(0)
    return ByteArrayOutputStream().use { out ->
        if (bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) out.toByteArray() else ByteArray(0)
    }
}

internal actual suspend fun GraphicsLayer.captureImage(): ImageBitmap =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) toImageBitmap() else captureThroughImageReader()

/**
 * Android 8.x: draws the layer into an [ImageReader], as Compose's own capture does there, but reads the pixels row by
 * row ([rgbaPlaneToArgb]). Compose reads them as one run, so on phones whose graphics pad each row (seen on the Fujitsu
 * F-01L) a shared card came out slanted, with a see-through strip at the end of every row. Android 9 and newer capture
 * through a Picture instead and are unaffected.
 */
@SuppressLint("WrongConstant") // ImageReader takes PixelFormat.RGBA_8888 as well as ImageFormat values.
private suspend fun GraphicsLayer.captureThroughImageReader(): ImageBitmap {
    val width = size.width
    val height = size.height
    val reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 1)
    try {
        val image = suspendCancellableCoroutine<Image> { continuation ->
            reader.setOnImageAvailableListener(
                { ready -> ready.acquireLatestImage()?.let { if (continuation.isActive) continuation.resume(it) else it.close() } },
                Handler(Looper.myLooper() ?: Looper.getMainLooper()),
            )
            val canvas = reader.surface.lockHardwareCanvas()
            try {
                canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(canvas), Size(width.toFloat(), height.toFloat())) {
                    drawLayer(this@captureThroughImageReader)
                }
            } finally {
                reader.surface.unlockCanvasAndPost(canvas)
            }
        }
        return withContext(Dispatchers.Default) {
            image.use {
                val plane = it.planes[0]
                val pixels = rgbaPlaneToArgb(plane.buffer, width, height, plane.rowStride, plane.pixelStride)
                Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()
            }
        }
    } finally {
        reader.close()
    }
}
