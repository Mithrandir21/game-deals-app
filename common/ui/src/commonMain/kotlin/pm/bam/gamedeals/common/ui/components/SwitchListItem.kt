package pm.bam.gamedeals.common.ui.components

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth

/**
 * A list row with a switch at its end. Large text and zoom: when the text would get room for fewer than about a dozen
 * characters a line beside the switch, the switch moves under the text instead, so no word breaks mid-way.
 */
@Composable
fun SwitchListItem(
    headline: @Composable () -> Unit,
    switch: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
) {
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val textRoom = maxWidth - LIST_ITEM_PADDING - SWITCH_WIDTH
        val stacked = textRoom < rememberTextWidth(LINE_SAMPLE, MaterialTheme.typography.bodyLarge) * STACK_AT
        if (stacked) {
            ListItem(
                headlineContent = headline,
                supportingContent = {
                    Column {
                        supporting?.invoke()
                        switch()
                    }
                },
            )
        } else {
            ListItem(
                headlineContent = headline,
                supportingContent = supporting,
                trailingContent = switch,
            )
        }
    }
}

/** Material's list item padding around its text and trailing content (16 dp each side, 16 dp between). */
private val LIST_ITEM_PADDING = 48.dp
private val SWITCH_WIDTH = 52.dp
private const val LINE_SAMPLE = "Red Dead Redemption"
private const val STACK_AT = 0.6f
