package pm.bam.gamedeals.common.ui.share

import java.nio.ByteBuffer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Reading a captured card's pixels on Android 8.x, where Compose's own capture ignores padded rows. */
class ImagePlanePixelsTest {

    // Fujitsu F-01L, Test Lab 12 Dec 2026: a 360 px wide card came back with rows 384 px long. Read as one run of pixels,
    // every row started 24 px further along, so the shared card slanted and each row ended in a see-through strip.
    @Test
    fun padded_rows_come_out_straight_and_solid() {
        val width = 360
        val height = 6
        val rowPixels = 384
        val plane = plane(width, height, rowPixels)

        val pixels = rgbaPlaneToArgb(plane, width, height, rowStride = rowPixels * 4, pixelStride = 4)

        for (y in 0 until height) {
            for (x in 0 until width) {
                assertEquals("pixel ($x, $y)", expected(x, y), pixels[y * width + x])
            }
        }
    }

    @Test
    fun rows_without_padding_read_straight_through() {
        val width = 37
        val height = 5
        val plane = plane(width, height, rowPixels = width)

        val pixels = rgbaPlaneToArgb(plane, width, height, rowStride = width * 4, pixelStride = 4)

        assertEquals((0 until height).flatMap { y -> (0 until width).map { x -> expected(x, y) } }, pixels.toList())
    }

    @Test
    fun red_green_blue_alpha_bytes_become_one_argb_colour() {
        val plane = ByteBuffer.wrap(byteArrayOf(0x33, 0x55, 0xAA.toByte(), 0xFF.toByte()))

        val pixels = rgbaPlaneToArgb(plane, width = 1, height = 1, rowStride = 4, pixelStride = 4)

        assertEquals(0xFF3355AA.toInt(), pixels.single())
    }

    /** An RGBA plane whose pixel (x, y) is red x, green y, blue 0x55, opaque; the padding is left see-through black. */
    private fun plane(width: Int, height: Int, rowPixels: Int): ByteBuffer {
        val buffer = ByteBuffer.allocate(rowPixels * height * 4)
        for (y in 0 until height) {
            for (x in 0 until width) {
                val at = (y * rowPixels + x) * 4
                buffer.put(at, x.toByte())
                buffer.put(at + 1, y.toByte())
                buffer.put(at + 2, 0x55)
                buffer.put(at + 3, 0xFF.toByte())
            }
        }
        return buffer
    }

    private fun expected(x: Int, y: Int): Int = (0xFF shl 24) or ((x and 0xFF) shl 16) or ((y and 0xFF) shl 8) or 0x55
}
