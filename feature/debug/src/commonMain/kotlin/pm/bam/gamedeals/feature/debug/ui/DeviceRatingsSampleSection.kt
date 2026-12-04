package pm.bam.gamedeals.feature.debug.ui

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.ListItem
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsSampleMode
import pm.bam.gamedeals.feature.debug.generated.resources.Res
import pm.bam.gamedeals.feature.debug.generated.resources.debug_device_ratings_sample_desc
import pm.bam.gamedeals.feature.debug.generated.resources.debug_device_ratings_sample_row

/**
 * "Sample device ratings" switch — a [DebugScreen] section. With it on, every game gets made-up Steam Deck and Linux
 * ratings and checks, so those screens can be reviewed before the Worker serves real ones. The feature itself still
 * needs the device_ratings switch on (Feature switches above). [DeviceRatingsSampleMode] ignores it in release builds.
 */
@Composable
internal fun DeviceRatingsSampleSection() {
    val sample: DeviceRatingsSampleMode = koinInject()
    val scope = rememberCoroutineScope()
    val on by sample.observe().collectAsState(initial = false)

    ListItem(
        modifier = Modifier.toggleable(value = on, role = Role.Switch) { scope.launch { sample.set(it) } },
        headlineContent = { Text(stringResource(Res.string.debug_device_ratings_sample_row)) },
        supportingContent = { Text(stringResource(Res.string.debug_device_ratings_sample_desc)) },
        trailingContent = { Switch(checked = on, onCheckedChange = null) },
    )
}
