package pm.bam.gamedeals.common.ui.share

import java.nio.ByteBuffer

/**
 * The ARGB pixels of an RGBA_8888 image plane, read row by row.
 *
 * A plane's rows can be longer than the image is wide, because graphics drivers pad them: the Fujitsu F-01L pads each
 * row to a multiple of 64 pixels. Reading the buffer as one run of width x height pixels, as Compose's own capture does
 * on Android 8.1 and older, then slants the picture and leaves a see-through strip at the end of every row.
 */
internal fun rgbaPlaneToArgb(buffer: ByteBuffer, width: Int, height: Int, rowStride: Int, pixelStride: Int): IntArray {
    val pixels = IntArray(width * height)
    for (y in 0 until height) {
        val rowStart = y * rowStride
        for (x in 0 until width) {
            val at = rowStart + x * pixelStride
            val red = buffer.get(at).toInt() and 0xFF
            val green = buffer.get(at + 1).toInt() and 0xFF
            val blue = buffer.get(at + 2).toInt() and 0xFF
            val alpha = buffer.get(at + 3).toInt() and 0xFF
            pixels[y * width + x] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
        }
    }
    return pixels
}
