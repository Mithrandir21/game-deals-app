package pm.bam.gamedeals.common.ui.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class IosTextSizeTest {

    @Test
    fun the_default_size_is_normal_text() {
        assertEquals(1f, IosTextSize.Large.fontScale)
    }

    // iPhone check of 1.8.0: AX2 grew only about 1.5 times; iPhone's own apps grow about twice.
    @Test
    fun ax2_is_about_twice_the_default() {
        assertEquals(33f / 17f, IosTextSize.AccessibilityLarge.fontScale, 0.001f)
    }

    @Test
    fun sizes_grow_in_order_and_stop_at_twice_the_default() {
        val scales = IosTextSize.entries.map { it.fontScale }
        assertEquals(scales.sorted(), scales)
        assertTrue(IosTextSize.ExtraSmall.fontScale < 1f)
        assertEquals(2f, IosTextSize.AccessibilityExtraExtraExtraLarge.fontScale)
        assertEquals(2f, IosTextSize.AccessibilityExtraLarge.fontScale)
    }
}
