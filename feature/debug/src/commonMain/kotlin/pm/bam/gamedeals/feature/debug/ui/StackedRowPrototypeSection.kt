package pm.bam.gamedeals.feature.debug.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import org.jetbrains.compose.resources.stringResource
import pm.bam.gamedeals.common.ui.layout.StackedRowPrototype
import pm.bam.gamedeals.feature.debug.generated.resources.Res
import pm.bam.gamedeals.feature.debug.generated.resources.debug_stacked_row_picture_desc
import pm.bam.gamedeals.feature.debug.generated.resources.debug_stacked_row_picture_row

/** PROTOTYPE: flips where stacked game rows put their picture, for the large-text review. Removed once Bam picks. */
@Composable
internal fun StackedRowPrototypeSection() {
    val on = StackedRowPrototype.pictureAbove
    ListItem(
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { StackedRowPrototype.pictureAbove = it },
        headlineContent = { Text(stringResource(Res.string.debug_stacked_row_picture_row)) },
        supportingContent = { Text(stringResource(Res.string.debug_stacked_row_picture_desc)) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
    )
}
