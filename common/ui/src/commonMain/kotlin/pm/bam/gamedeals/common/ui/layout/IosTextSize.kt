package pm.bam.gamedeals.common.ui.layout

/**
 * iPhone's text sizes (Settings > Accessibility > Display & Text Size > Larger Text), from smallest to largest. The
 * iPhone app maps the system setting onto these and shows text at [fontScale].
 */
enum class IosTextSize(private val bodyPoints: Int) {
    ExtraSmall(14),
    Small(15),
    Medium(16),
    Large(17),
    ExtraLarge(19),
    ExtraExtraLarge(21),
    ExtraExtraExtraLarge(23),
    AccessibilityMedium(28),
    AccessibilityLarge(33),
    AccessibilityExtraLarge(40),
    AccessibilityExtraExtraLarge(47),
    AccessibilityExtraExtraExtraLarge(53),
    ;

    /**
     * How much bigger than the default ("Large") the app's text is: the same growth as iPhone's own body text, so
     * AX2 is about twice the size, as in iPhone's own apps. The framework's default grew only about 1.5 times there.
     * Capped at [MAX_FONT_SCALE], the largest size the app's layouts are designed and tested for (Android's 200%).
     */
    val fontScale: Float get() = minOf(bodyPoints / Large.bodyPoints.toFloat(), MAX_FONT_SCALE)

    companion object {
        const val MAX_FONT_SCALE = 2f
    }
}
