package pm.bam.gamedeals.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.util.TypedValue
import android.view.ContextThemeWrapper
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.appwidget.cornerRadius
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.height
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap

// Shared pieces of the home-screen widgets (FreeGamesWidget, WaitlistDealsWidget).

/** Most game rows any widget shows; also how many thumbnails a widget downloads. */
internal const val WIDGET_MAX_ROWS = 7

/** Narrower than this (about 2 cells) a widget shows one game large instead of rows. */
internal val WIDGET_NARROW_WIDTH = 180.dp

/** Padding plus the header, at normal text size. */
private val CHROME_HEIGHT = 48.dp

/** One game row at normal text size: a 32 dp thumbnail beside two lines of text, plus the gap below it. */
private val ROW_HEIGHT = 40.dp

/** How many game rows fit a widget of [size]; 1 for a narrow widget. [rowHeight] and [chromeHeight] grow with larger text. */
internal fun widgetRows(size: DpSize, rowHeight: Dp = ROW_HEIGHT, chromeHeight: Dp = CHROME_HEIGHT): Int =
    if (size.width < WIDGET_NARROW_WIDTH) 1 else ((size.height - chromeHeight) / rowHeight).toInt().coerceIn(1, WIDGET_MAX_ROWS)

/**
 * [widgetRows] at the phone's text size. A row is its 32 dp thumbnail or its two text lines (13 sp title, 11 sp price),
 * whichever is taller, plus the gap; the chrome is the padding, the header and the space under it. At normal text size
 * this matches the fixed numbers; with larger text, fewer rows fit and none is cut off at the bottom.
 */
@Composable
internal fun widgetRowsAtTextSize(size: DpSize): Int {
    val context = LocalContext.current
    val row = maxOf(ROW_THUMBNAIL_HEIGHT, context.widgetLineHeight(13f, bold = true) + context.widgetLineHeight(11f)) + ROW_GAP
    return widgetRows(size, rowHeight = maxOf(ROW_HEIGHT, row), chromeHeight = maxOf(CHROME_HEIGHT, widgetChromeHeight(context)))
}

private val ROW_THUMBNAIL_HEIGHT = 32.dp
private val ROW_GAP = 8.dp

/** Padding around a list widget's content (each side). */
internal val WIDGET_PADDING = 12.dp

/** Space between the header and what's under it. */
internal val WIDGET_HEADER_GAP = 6.dp

/**
 * Spare height a stack of widget views needs beyond their measured total: each view takes whole pixels, so four lines
 * and their padding came out 3 px taller than measured and the last line was cut (Android 8 to 11 at 200% text, found
 * in Test Lab).
 */
internal val WIDGET_ROUNDING_SLACK = 2.dp

/** The header row's height at the phone's text size: its 16 dp icon or one line of 13 sp bold text. */
internal fun widgetHeaderHeight(context: Context): Dp = maxOf(16.dp, context.widgetLineHeight(13f, bold = true))

private fun widgetChromeHeight(context: Context): Dp = WIDGET_PADDING * 2 + widgetHeaderHeight(context) + WIDGET_HEADER_GAP

/**
 * How tall [text] is when a widget draws it at [sizeSp] wrapped to [width]: measured with the phone's own font and text
 * size, the way the widget's TextView lays it out. Widgets have to pick a layout before they're drawn, so they use
 * this to keep every line whole instead of guessing from fixed sizes.
 */
internal fun Context.widgetTextHeight(text: CharSequence, sizeSp: Float, width: Dp, bold: Boolean = false, maxLines: Int = Int.MAX_VALUE): Dp =
    widgetTextLayout(text, sizeSp, width, bold, maxLines).let { (it.height / resources.displayMetrics.density).dp }

/** Whether [text] at [sizeSp], wrapped to [width], fits [height] whole: every line shown and no word broken across two. */
internal fun Context.widgetTextFitsWhole(text: CharSequence, sizeSp: Float, width: Dp, height: Dp, bold: Boolean = false): Boolean {
    val layout = widgetTextLayout(text, sizeSp, width, bold, Int.MAX_VALUE)
    if (layout.height / resources.displayMetrics.density > height.value) return false
    // A line that ends inside a word broke it: lines end after a space or a hyphen otherwise.
    return (0 until layout.lineCount - 1).all { line ->
        val end = layout.getLineEnd(line)
        end > 0 && (text[end - 1].isWhitespace() || text[end - 1] == '-')
    }
}

/** How many lines [text] takes when a widget draws it at [sizeSp] wrapped to [width]. */
internal fun Context.widgetTextLines(text: CharSequence, sizeSp: Float, width: Dp, bold: Boolean = false): Int =
    widgetTextLayout(text, sizeSp, width, bold, Int.MAX_VALUE).lineCount

/** The most whole lines of [text] (at [sizeSp], wrapped to [width]) that fit in [height]; 0 when not even one does. */
internal fun Context.widgetLinesThatFit(text: CharSequence, sizeSp: Float, width: Dp, height: Dp, bold: Boolean = false): Int {
    val needed = widgetTextLines(text, sizeSp, width, bold)
    return (needed downTo 1).firstOrNull { widgetTextHeight(text, sizeSp, width, bold, maxLines = it) <= height } ?: 0
}

/** One line of [sizeSp] text at the phone's text size. */
internal fun Context.widgetLineHeight(sizeSp: Float, bold: Boolean = false): Dp = widgetTextHeight("Ag", sizeSp, 1_000.dp, bold)

private fun Context.widgetTextLayout(text: CharSequence, sizeSp: Float, width: Dp, bold: Boolean, maxLines: Int): StaticLayout {
    val template = widgetTextTemplate(sizeSp)
    val paint = TextPaint(template?.paint ?: TextPaint(Paint.ANTI_ALIAS_FLAG)).apply {
        if (template == null) textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, resources.displayMetrics)
        val base = template?.typeface ?: Typeface.DEFAULT
        typeface = if (bold) Typeface.create(base, Typeface.BOLD) else base
    }
    val widthPx = (width.value * resources.displayMetrics.density).toInt().coerceAtLeast(1)
    return StaticLayout.Builder.obtain(text, 0, text.length, paint, widthPx)
        .setMaxLines(maxLines)
        .setEllipsize(TextUtils.TruncateAt.END)
        .apply {
            if (template != null) {
                setBreakStrategy(template.breakStrategy)
                setHyphenationFrequency(template.hyphenationFrequency)
                setIncludePad(template.includeFontPadding)
                setLineSpacing(template.lineSpacingExtra, template.lineSpacingMultiplier)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) setUseLineSpacingFromFallbacks(template.isFallbackLineSpacing)
            }
        }
        .build()
}

/**
 * A text view styled the way a launcher shows widget text: with the phone's device-default theme, so it has the font
 * the phone uses there. That isn't always the standard font (Pixels use Google Sans, which is taller), and measuring
 * with the wrong one cut the last line off. Null if a text view can't be made here; the standard font is used then.
 */
private fun Context.widgetTextTemplate(sizeSp: Float): TextView? = runCatching {
    TextView(ContextThemeWrapper(this, android.R.style.Theme_DeviceDefault)).apply {
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp)
    }
}.getOrNull()

/**
 * A list widget's header with a message under it (signed out, nothing on sale, an error), fitted to [size]: the message
 * gets as many whole lines as fit and ends in "…" if it's longer. When not even one line fits under the header, the
 * header goes, since the message is what the person needs to read.
 */
@Composable
internal fun WidgetHeaderAndMessage(@StringRes header: Int, icon: Int, @StringRes message: Int, size: DpSize) {
    val context = LocalContext.current
    val innerWidth = size.width - WIDGET_PADDING * 2
    val innerHeight = size.height - WIDGET_PADDING * 2
    val underHeader = innerHeight - widgetHeaderHeight(context) - WIDGET_HEADER_GAP
    val text = context.getString(message)
    val needed = context.widgetTextLines(text, MESSAGE_SP, innerWidth)
    // Whole lines only, so the last one is never cut through.
    val linesUnderHeader = context.widgetLinesThatFit(text, MESSAGE_SP, innerWidth, underHeader)
    // Keep the header when the message still gets two lines under it (or all it needs, if that's fewer).
    if (linesUnderHeader >= minOf(needed, 2)) {
        WidgetHeader(header, icon)
        Spacer(GlanceModifier.height(WIDGET_HEADER_GAP))
        WidgetMessage(message, maxLines = linesUnderHeader)
    } else {
        WidgetMessage(message, maxLines = context.widgetLinesThatFit(text, MESSAGE_SP, innerWidth, innerHeight).coerceAtLeast(1))
    }
}

private const val MESSAGE_SP = 13f

private const val THUMBNAIL_WIDTH_PX = 240
private const val THUMBNAIL_HEIGHT_PX = 112

/** Downloads a small thumbnail. Widgets live in another process with a tight bitmap budget, so keep it small. */
internal suspend fun loadWidgetThumbnail(context: Context, url: String?): Bitmap? {
    if (url.isNullOrBlank()) return null
    val request = ImageRequest.Builder(context)
        .data(url)
        .size(THUMBNAIL_WIDTH_PX, THUMBNAIL_HEIGHT_PX)
        .allowHardware(false) // RemoteViews can't carry hardware bitmaps.
        .build()
    return (SingletonImageLoader.get(context).execute(request) as? SuccessResult)?.image?.toBitmap()
}

@Composable
internal fun WidgetHeader(@StringRes text: Int, icon: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Image(
            provider = ImageProvider(icon),
            contentDescription = null,
            colorFilter = ColorFilter.tint(GlanceTheme.colors.primary),
            modifier = GlanceModifier.size(16.dp),
        )
        Spacer(GlanceModifier.width(6.dp))
        Text(
            text = LocalContext.current.getString(text),
            // One line: a wrapped header pushes everything under it out of a small widget.
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
internal fun WidgetMessage(@StringRes text: Int, maxLines: Int = Int.MAX_VALUE) {
    Text(
        text = LocalContext.current.getString(text),
        maxLines = maxLines,
        style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
    )
}

@Composable
internal fun WidgetThumbnail(bitmap: Bitmap?, modifier: GlanceModifier) {
    if (bitmap != null) {
        Image(
            provider = ImageProvider(bitmap),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier.cornerRadius(4.dp),
        )
    } else {
        Box(modifier = modifier.cornerRadius(4.dp).background(GlanceTheme.colors.surfaceVariant)) {}
    }
}
