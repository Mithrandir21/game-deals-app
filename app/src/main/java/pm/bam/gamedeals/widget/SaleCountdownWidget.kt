package pm.bam.gamedeals.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.annotation.VisibleForTesting
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import pm.bam.gamedeals.R
import pm.bam.gamedeals.domain.repositories.salecalendar.SaleCalendarRepository
import pm.bam.gamedeals.domain.repositories.salecalendar.SaleCountdown
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.shortcuts.AppShortcut
import kotlinx.coroutines.flow.Flow
import java.util.Date
import java.util.Locale

class SaleCountdownWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = SaleCountdownWidget()
}

/**
 * The sale to count down to on Steam, Epic or GOG, from the Worker's hand-typed dates ([SaleCalendarRepository], which
 * picks between big sales and smaller fests): "Steam Winter Sale · Ends in 5 days". Redrawn every hour by the system
 * (`sale_countdown_widget_info.xml`), so the count is right to the hour. Tapping opens the Deals tab. With the
 * [FeatureFlag.SaleCountdown] switch off it is a plain "Tap for today's deals" tile, as a placed widget can't be removed.
 * One row high (its default size) it shows only the sale and its count, as the full layout needs about two rows.
 */
class SaleCountdownWidget : GlanceAppWidget(), KoinComponent {

    // The real size, so the layout can drop lines when the widget is one row high.
    override val sizeMode: SizeMode = SizeMode.Exact

    private val saleCalendarRepository: SaleCalendarRepository by inject()
    private val featureFlags: FeatureFlags by inject()

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = load(context, System.currentTimeMillis())
        provideContent {
            GlanceTheme {
                LiveSaleCountdownContent(
                    loaded = state,
                    switchedOn = featureFlags.observe(FeatureFlag.SaleCountdown),
                    reload = { load(context, System.currentTimeMillis()) },
                )
            }
        }
    }

    @VisibleForTesting
    internal suspend fun load(context: Context, nowMillis: Long): SaleCountdownState {
        // The hourly redraw runs without the app being opened, so it is also how a switch flip reaches the widget.
        featureFlags.awaitRefresh()
        if (!featureFlags.isEnabled(FeatureFlag.SaleCountdown)) return SaleCountdownState.SwitchedOff
        val countdown = saleCalendarRepository.currentCountdown() ?: return SaleCountdownState.NoSale
        return SaleCountdownState.Counting(countdown.toUi(context, nowMillis))
    }
}

/** What the countdown widget shows. */
internal sealed interface SaleCountdownState {
    /** The sale countdown is switched off: a plain tile that opens Deals. */
    data object SwitchedOff : SaleCountdownState

    /** No sale is listed ahead. */
    data object NoSale : SaleCountdownState

    data class Counting(val ui: SaleCountdownUi) : SaleCountdownState
}

@Immutable
internal data class SaleCountdownUi(
    /** e.g. "Steam Winter Sale". */
    val name: String,
    /** e.g. "Ends in 5 days". */
    val headline: String,
    /** e.g. "Steam · ends Jan 4". */
    val detail: String,
)

internal fun SaleCountdown.toUi(context: Context, nowMillis: Long): SaleCountdownUi {
    val running = this is SaleCountdown.Running
    val target = if (running) sale.endEpochMs else sale.startEpochMs
    val amount = when (val left = timeLeft(nowMillis, target)) {
        is TimeLeft.Days -> context.resources.getQuantityString(R.plurals.widget_sale_days, left.days, left.days)
        is TimeLeft.Hours -> context.resources.getQuantityString(R.plurals.widget_sale_hours, left.hours, left.hours)
        TimeLeft.UnderAnHour -> context.getString(R.string.widget_sale_under_an_hour)
    }
    val date = DateFormat.format(DateFormat.getBestDateTimePattern(Locale.getDefault(), "MMMd"), Date(target)).toString()
    return SaleCountdownUi(
        name = sale.name,
        headline = context.getString(if (running) R.string.widget_sale_ends_in else R.string.widget_sale_starts_in, amount),
        detail = context.getString(if (running) R.string.widget_sale_ends_on else R.string.widget_sale_starts_on, sale.store, date),
    )
}

/** How long until a sale starts or ends, rounded down: whole days from two days out, whole hours below that. */
internal sealed interface TimeLeft {
    data class Days(val days: Int) : TimeLeft
    data class Hours(val hours: Int) : TimeLeft
    data object UnderAnHour : TimeLeft
}

private const val HOUR_MS = 60L * 60 * 1000
private const val DAY_MS = 24 * HOUR_MS

internal fun timeLeft(nowMillis: Long, targetMillis: Long): TimeLeft {
    val left = (targetMillis - nowMillis).coerceAtLeast(0)
    return when {
        left >= 2 * DAY_MS -> TimeLeft.Days((left / DAY_MS).toInt())
        left >= HOUR_MS -> TimeLeft.Hours((left / HOUR_MS).toInt())
        else -> TimeLeft.UnderAnHour
    }
}

/**
 * [loaded], but following the remote switch live. While a widget's session is open (about a minute after each
 * redraw), an update only recomposes it without loading again, so a switch flipped in that time would otherwise
 * not show until the next hourly redraw. Switched back on after loading as off, it reads the sale dates then.
 */
@Composable
internal fun LiveSaleCountdownContent(loaded: SaleCountdownState, switchedOn: Flow<Boolean>, reload: suspend () -> SaleCountdownState) {
    val on by switchedOn.collectAsState(initial = loaded != SaleCountdownState.SwitchedOff)
    val shown by produceState(initialValue = loaded, on) { value = shownState(loaded, on, reload) }
    SaleCountdownContent(shown)
}

/** What to draw while the switch is [switchedOn], given what the session [loaded]. */
internal suspend fun shownState(
    loaded: SaleCountdownState,
    switchedOn: Boolean,
    reload: suspend () -> SaleCountdownState,
): SaleCountdownState = when {
    !switchedOn -> SaleCountdownState.SwitchedOff
    loaded == SaleCountdownState.SwitchedOff -> reload()
    else -> loaded
}

/** How much of the countdown fits: everything, the sale and its count, or the count alone. */
internal enum class CountdownLayout { FULL, COMPACT, COUNT_ONLY }

private const val NAME_SP = 14f
private const val FULL_HEADLINE_SP = 18f
private const val COMPACT_HEADLINE_SP = 16f
/** The smallest the count shrinks to when it's alone: 20 sp at 200% text, still larger than at normal size. */
private const val MIN_COUNT_SP = 10f
private const val DETAIL_SP = 12f
private val FULL_PADDING = 12.dp
private val COMPACT_PADDING = 8.dp

/**
 * The most of [ui] that fits a widget of [size] with every line whole, measured at the phone's own text size: the full
 * layout (header, sale, count and date), then the sale and its count, then the count alone. The count is what the
 * widget is for, so it is the last thing to go. Before this, fixed sizes cut the count in half on a typical small
 * one-row widget and with larger text (found by the real-device widget test, 2026-11-25).
 */
internal fun countdownLayout(context: Context, size: DpSize, ui: SaleCountdownUi): CountdownLayout {
    val fullWidth = size.width - FULL_PADDING * 2
    val full = FULL_PADDING * 2 + widgetHeaderHeight(context) + WIDGET_HEADER_GAP +
        context.widgetTextHeight(ui.name, NAME_SP, fullWidth, bold = true, maxLines = 1) +
        context.widgetTextHeight(ui.headline, FULL_HEADLINE_SP, fullWidth, bold = true, maxLines = 2) +
        context.widgetTextHeight(ui.detail, DETAIL_SP, fullWidth, maxLines = 1)
    if (full + WIDGET_ROUNDING_SLACK <= size.height) return CountdownLayout.FULL
    val compactWidth = size.width - FULL_PADDING * 2
    val compact = COMPACT_PADDING * 2 +
        context.widgetTextHeight(ui.name, NAME_SP, compactWidth, bold = true, maxLines = 1) +
        context.widgetTextHeight(ui.headline, COMPACT_HEADLINE_SP, compactWidth, bold = true, maxLines = 2)
    return if (compact + WIDGET_ROUNDING_SLACK <= size.height) CountdownLayout.COMPACT else CountdownLayout.COUNT_ONLY
}

@Composable
internal fun SaleCountdownContent(state: SaleCountdownState) {
    val context = LocalContext.current
    val size = LocalSize.current
    val layout = (state as? SaleCountdownState.Counting)?.let { countdownLayout(context, size, it.ui) } ?: CountdownLayout.FULL
    val compact = layout != CountdownLayout.FULL
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(16.dp)
            .padding(horizontal = FULL_PADDING, vertical = if (compact) COMPACT_PADDING else FULL_PADDING)
            .clickable(actionStartActivity(AppShortcut.Deals.intent(context))),
        verticalAlignment = if (compact) Alignment.CenterVertically else Alignment.Top,
    ) {
        when (state) {
            SaleCountdownState.SwitchedOff -> {
                WidgetHeader(R.string.app_name, R.drawable.ic_widget_gift)
                Spacer(GlanceModifier.height(6.dp))
                Text(
                    text = context.getString(R.string.widget_sale_switched_off),
                    style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
                )
            }
            SaleCountdownState.NoSale -> {
                WidgetHeader(R.string.widget_sale_countdown_header, R.drawable.ic_widget_timer)
                Spacer(GlanceModifier.height(6.dp))
                WidgetMessage(R.string.widget_sale_none)
            }
            is SaleCountdownState.Counting -> if (layout == CountdownLayout.COMPACT) {
                CompactSaleCountdownLines(state.ui, withName = true, headlineSp = COMPACT_HEADLINE_SP, maxHeadlineLines = 2)
            } else if (layout == CountdownLayout.COUNT_ONLY) {
                val headlineSp = countOnlySp(context, size, state.ui)
                CompactSaleCountdownLines(state.ui, withName = false, headlineSp = headlineSp, maxHeadlineLines = countOnlyLines(context, size, state.ui, headlineSp))
            } else {
                WidgetHeader(R.string.widget_sale_countdown_header, R.drawable.ic_widget_timer)
                Spacer(GlanceModifier.height(6.dp))
                SaleCountdownLines(state.ui)
            }
        }
    }
}

@Composable
private fun SaleCountdownLines(state: SaleCountdownUi) {
    Column {
        Text(
            text = state.name,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = state.headline,
            maxLines = 2,
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 18.sp, fontWeight = FontWeight.Bold),
        )
        Text(
            text = state.detail,
            maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp),
        )
    }
}

/**
 * One row high: the sale and its count, or the count alone when the sale doesn't fit too. The count may take two lines
 * ("Ends in under an hour" on a narrow widget), or as many whole lines as fit when it's alone.
 */
@Composable
private fun CompactSaleCountdownLines(state: SaleCountdownUi, withName: Boolean, headlineSp: Float, maxHeadlineLines: Int) {
    Column {
        if (withName) {
            Text(
                text = state.name,
                maxLines = 1,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Bold),
            )
        }
        Text(
            text = state.headline,
            maxLines = maxHeadlineLines,
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = headlineSp.sp, fontWeight = FontWeight.Bold),
        )
    }
}

/** Whole lines of the count at [sizeSp] that fit the compact widget's height, at least one. */
private fun countOnlyLines(context: Context, size: DpSize, ui: SaleCountdownUi, sizeSp: Float): Int =
    context.widgetLinesThatFit(ui.headline, sizeSp, size.width - FULL_PADDING * 2, size.height - COMPACT_PADDING * 2, bold = true)
        .coerceAtLeast(1)

/**
 * The count's text size when it's alone: its usual size, or smaller until it fits whole, every word on a line and every
 * line shown. At 200% text on Android 11 and older, whose launchers pad widgets, "Starts" alone was wider than a
 * one-cell widget and the count was cut to "Sta…" (found in Test Lab). Never below [MIN_COUNT_SP].
 */
private fun countOnlySp(context: Context, size: DpSize, ui: SaleCountdownUi): Float {
    val width = size.width - FULL_PADDING * 2
    val height = size.height - COMPACT_PADDING * 2
    return generateSequence(COMPACT_HEADLINE_SP) { it - 1f }.takeWhile { it >= MIN_COUNT_SP }
        .firstOrNull { context.widgetTextFitsWhole(ui.headline, it, width, height, bold = true) } ?: MIN_COUNT_SP
}
