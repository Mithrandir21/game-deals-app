package pm.bam.gamedeals.feature.game.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import pm.bam.gamedeals.common.ui.layout.rememberWidestTextWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pm.bam.gamedeals.common.ui.devices.LocalDeviceFeature
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.MyDevicesSheet
import pm.bam.gamedeals.common.ui.devices.isTop
import pm.bam.gamedeals.common.ui.devices.labelRes
import pm.bam.gamedeals.common.ui.devices.nameRes
import pm.bam.gamedeals.common.ui.signals.LocalGameSignals
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.DeviceCheck
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.feature.game.generated.resources.Res
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_base_game
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_change
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_anti_cheat
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_cloud_saves
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_controls_ok
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_controls_partial
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_external_controllers
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_glyphs_ok
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_glyphs_other
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_keyboard
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_launcher
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_performance_bad
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_performance_ok
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_resolution
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_text_ok
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_text_small
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_unknown_note
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_check_unknown_problem
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_checks_hide
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_checks_show
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_linux_native
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_linux_no
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_linux_yes
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_mac
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_not_on_steam
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_not_yet
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_pick
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_prompt
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_prompt_computers
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_source
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_source_computers
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_title
import pm.bam.gamedeals.feature.game.generated.resources.game_devices_unavailable

/** What the section knows about the game's ratings. */
@Immutable
internal sealed interface DevicesLoad {
    data object Loading : DevicesLoad
    data class Loaded(val ratings: DeviceRatings) : DevicesLoad

    /** ITAD has no Steam app for the game, so Valve has nothing to rate. */
    data object NotOnSteam : DevicesLoad

    /** A Steam game the Worker hasn't fetched ratings for yet (it does so hourly). */
    data object NotYet : DevicesLoad

    /** The signals call failed or the Worker is still fetching the game. */
    data object Unavailable : DevicesLoad
}

/**
 * The Steam Deck and Linux section of the game page, shown to everyone while the feature is on: Valve's rating on each
 * device, the Mac and Linux versions, Valve's Deck checks, and a prompt to pick devices (or change them). [stores] is what
 * any store selling the game lists.
 */
@Composable
internal fun DevicesSection(gameId: String, stores: CopyPlatforms, modifier: Modifier = Modifier) {
    val feature = LocalDeviceFeature.current
    if (!feature.enabled) return
    val signalsRepository = LocalGameSignals.current
    val devicesRepository = LocalDeviceRatings.current
    var load by remember(gameId) { mutableStateOf<DevicesLoad>(DevicesLoad.Loading) }
    var checks by remember(gameId) { mutableStateOf<DeviceChecks?>(null) }
    var picking by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(gameId, signalsRepository, devicesRepository) {
        val known = devicesRepository.knownRatings(listOf(gameId))[gameId]
        if (known != null) load = DevicesLoad.Loaded(known)
        var signals = signalsRepository.getSignals(listOf(gameId))[gameId]
        if (signals == null && known == null) {
            // The Worker may still be fetching the game; ask once more, like rows do. Until then the card stays as it is
            // while loading: "aren't loading" would be wrong for a game the Worker simply hasn't seen yet.
            delay(RECHECK_MS)
            signals = signalsRepository.getSignals(listOf(gameId))[gameId]
        }
        val fresh = signals?.devices
        load = when {
            fresh != null -> DevicesLoad.Loaded(fresh)
            known != null -> DevicesLoad.Loaded(known)
            signals == null -> DevicesLoad.Unavailable
            signals.steamAppId == null -> DevicesLoad.NotOnSteam
            else -> DevicesLoad.NotYet
        }
    }
    LaunchedEffect(gameId, devicesRepository) {
        checks = runCatching { devicesRepository.getChecks(gameId) }.getOrNull()
    }

    DevicesSectionContent(
        load = load,
        checks = checks,
        answered = feature.answered,
        onPickDevices = { picking = true },
        modifier = modifier,
        computers = feature.computers,
        stores = stores,
    )
    if (picking) MyDevicesSheet(onDismiss = { picking = false })
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DevicesSectionContent(
    load: DevicesLoad,
    checks: DeviceChecks?,
    answered: Boolean,
    onPickDevices: () -> Unit,
    modifier: Modifier = Modifier,
    /** Whether Mac and Linux PC are choices of their own ([DeviceFeature.computers]). */
    computers: Boolean = false,
    stores: CopyPlatforms = CopyPlatforms.Unknown,
) {
    // Laid out like the Links card below it: the heading inside the card, the device prompt at its foot.
    Card(modifier = modifier.fillMaxWidth().padding(horizontal = GameDealsCustomTheme.spacing.large)) {
        Column(
            modifier = Modifier.padding(GameDealsCustomTheme.spacing.large),
            verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        ) {
            SectionHeader(stringResource(Res.string.game_devices_title))
            when (load) {
                is DevicesLoad.Loaded -> RatingsTable(load.ratings, checks, computers, stores)
                DevicesLoad.Loading -> Unit
                DevicesLoad.NotOnSteam -> {
                    if (computers && (stores.linux || stores.mac)) RatingLines(versionLines(linux = stores.linux, mac = stores.mac, showNoLinux = false))
                    Note(stringResource(Res.string.game_devices_not_on_steam))
                }
                DevicesLoad.NotYet -> Note(stringResource(Res.string.game_devices_not_yet))
                DevicesLoad.Unavailable -> Note(stringResource(Res.string.game_devices_unavailable))
            }
            // Not for a game that isn't on Steam: there is no Steam version, and the note above already says why. Not while
            // loading either, as it may turn out not to be on Steam.
            if (load != DevicesLoad.NotOnSteam && load != DevicesLoad.Loading) {
                Text(
                    text = stringResource(if (computers) Res.string.game_devices_source_computers else Res.string.game_devices_source),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The prompt and its button share a line while both fit; otherwise the button goes under the prompt (at large
            // text the prompt was squeezed beside it to a letter or two a line).
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (!answered) {
                    Text(
                        text = stringResource(if (computers) Res.string.game_devices_prompt_computers else Res.string.game_devices_prompt),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(end = GameDealsCustomTheme.spacing.medium),
                    )
                }
                TextButton(onClick = onPickDevices, shape = MaterialTheme.shapes.small, contentPadding = FlushTextButtonPadding) {
                    Text(stringResource(if (answered) Res.string.game_devices_change else Res.string.game_devices_pick))
                }
            }
        }
    }
}

@Composable
private fun RatingsTable(ratings: DeviceRatings, checks: DeviceChecks?, computers: Boolean, stores: CopyPlatforms) {
    var showChecks by rememberSaveable { mutableStateOf(false) }
    val lines = ValveDevice.entries.map { device ->
        val rating = ratings.ratingFor(device)
        RatingLine(stringResource(device.nameRes(computers)), stringResource(rating.labelRes(device)), rating.color(device))
    } + versionLines(
        linux = ratings.nativeLinux || (computers && stores.linux),
        mac = computers && (ratings.mac || stores.mac),
        showNoLinux = true,
    )
    RatingLines(lines)
    if (ratings.fromBaseGame) Note(stringResource(Res.string.game_devices_base_game))
    val shown = checks?.items.orEmpty().mapNotNull { check -> check.wording()?.let { check to it } }
    if (shown.isNotEmpty()) {
        TextButton(onClick = { showChecks = !showChecks }, shape = MaterialTheme.shapes.small, contentPadding = FlushTextButtonPadding) {
            Text(stringResource(if (showChecks) Res.string.game_devices_checks_hide else Res.string.game_devices_checks_show))
        }
        if (showChecks) {
            val checkIconSize = with(LocalDensity.current) { 20.sp.toDp() }
            shown.forEach { (check, wording) ->
                Row(horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                    // The same size for every check, so their text starts in the same place; sized in sp, so it grows with
                    // the text (at the largest size it stayed small beside it on iPhone).
                    Icon(imageVector = check.icon(), contentDescription = null, tint = check.color(), modifier = Modifier.size(checkIconSize).testTag(DEVICE_CHECK_ICON_TAG))
                    Text(text = stringResource(wording), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * Whether the game has a version made for Mac and for Linux, in the picker's order. A missing Mac version isn't listed as "No": the app may just not
 * know of it yet. Steam's word on Linux is complete, so "No" shows for games on Steam ([showNoLinux]).
 */
@Composable
private fun versionLines(linux: Boolean, mac: Boolean, showNoLinux: Boolean): List<RatingLine> {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    val yes = stringResource(Res.string.game_devices_linux_yes)
    return listOfNotNull(
        if (mac) RatingLine(stringResource(Res.string.game_devices_mac), yes, color) else null,
        if (linux || showNoLinux) RatingLine(stringResource(Res.string.game_devices_linux_native), if (linux) yes else stringResource(Res.string.game_devices_linux_no), color) else null,
    )
}

/** A device (or a version made for a system) and Valve's rating for it, in the rating's colour. */
private data class RatingLine(val name: String, val value: String, val color: Color)

/**
 * The ratings list: names on the left and ratings at the right edge, or every rating under its name once the longest
 * name and rating can't share a line with a clear gap. All lines switch together, so the list stays even (at the
 * largest text on iPhone, "Steam Machine" ran straight into "Playable").
 */
@Composable
private fun RatingLines(lines: List<RatingLine>) {
    val nameStyle = MaterialTheme.typography.bodyMedium
    val valueStyle = MaterialTheme.typography.labelLarge
    val nameRoom = rememberWidestTextWidth(lines.map { it.name }, nameStyle)
    val valueRoom = rememberWidestTextWidth(lines.map { it.value }, valueStyle)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val stacked = nameRoom + GameDealsCustomTheme.spacing.large + valueRoom > maxWidth
        Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
            lines.forEach { line ->
                if (stacked) {
                    Column {
                        Text(line.name, style = nameStyle)
                        Text(line.value, style = valueStyle, color = line.color)
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(line.name, style = nameStyle)
                        Text(line.value, style = valueStyle, color = line.color)
                    }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun DeviceRating.color(device: ValveDevice): Color = when {
    isTop(device) -> MaterialTheme.colorScheme.primary
    this == DeviceRating.Playable -> MaterialTheme.colorScheme.onSurface
    this == DeviceRating.Unsupported -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

private fun DeviceCheck.icon(): ImageVector = when {
    passed -> Icons.Filled.Check
    failed -> Icons.Filled.Close
    else -> Icons.Outlined.Info
}

/** Test tag on each of Valve's check icons. */
internal const val DEVICE_CHECK_ICON_TAG = "device_check_icon"

/** A text button whose label lines up with the text above it (no start padding). */
private val FlushTextButtonPadding = PaddingValues(start = 0.dp, top = 8.dp, end = 12.dp, bottom = 8.dp)

@Composable
private fun DeviceCheck.color(): Color = when {
    passed -> MaterialTheme.colorScheme.primary
    failed -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

/**
 * Our own wording for Valve's checks (not Valve's text). A failed check or a note the app has no wording for is still
 * shown, generically, so a problem is never hidden; unknown passes and information are left out.
 */
internal fun DeviceCheck.wording(): StringResource? = when (token) {
    "DefaultConfigurationIsPerformant" -> Res.string.game_devices_check_performance_ok
    "UnsupportedGraphicsPerformance" -> Res.string.game_devices_check_performance_bad
    "DefaultControllerConfigFullyFunctional" -> Res.string.game_devices_check_controls_ok
    "DefaultControllerConfigNotFullyFunctional" -> Res.string.game_devices_check_controls_partial
    "ControllerGlyphsMatchDeckDevice" -> Res.string.game_devices_check_glyphs_ok
    "ControllerGlyphsDoNotMatchDeckDevice" -> Res.string.game_devices_check_glyphs_other
    "InterfaceTextIsLegible" -> Res.string.game_devices_check_text_ok
    "InterfaceTextIsNotLegible" -> Res.string.game_devices_check_text_small
    "TextInputDoesNotAutomaticallyInvokesKeyboard" -> Res.string.game_devices_check_keyboard
    "NativeResolutionNotDefault" -> Res.string.game_devices_check_resolution
    "LauncherInteractionIssues" -> Res.string.game_devices_check_launcher
    "ExternalControllersNotSupportedPrimaryPlayer" -> Res.string.game_devices_check_external_controllers
    "CrossPlatformCloudSavesNotSupported" -> Res.string.game_devices_check_cloud_saves
    "UnsupportedAntiCheatConfiguration" -> Res.string.game_devices_check_anti_cheat
    else -> when {
        failed -> Res.string.game_devices_check_unknown_problem
        type == 3 -> Res.string.game_devices_check_unknown_note
        else -> null
    }
}

/** A little longer than the signals repository waits before re-asking about a game the Worker is still fetching. */
private const val RECHECK_MS = 65_000L
