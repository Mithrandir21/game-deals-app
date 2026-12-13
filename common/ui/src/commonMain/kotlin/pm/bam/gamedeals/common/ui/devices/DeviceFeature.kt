package pm.bam.gamedeals.common.ui.devices

import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.TextButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import pm.bam.gamedeals.common.ui.generated.resources.Res
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_deck
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_frame
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_machine
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_steamos
import pm.bam.gamedeals.common.ui.generated.resources.device_name_deck
import pm.bam.gamedeals.common.ui.generated.resources.device_name_frame
import pm.bam.gamedeals.common.ui.generated.resources.device_name_machine
import pm.bam.gamedeals.common.ui.generated.resources.device_name_steamos
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_body
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_none
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_save
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_title
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_compatible
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_not_tested
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_playable
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_unsupported
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_verified
import pm.bam.gamedeals.common.ui.generated.resources.device_spoken_works
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.playableMarkDark
import pm.bam.gamedeals.common.ui.theme.playableMarkLight
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

/**
 * Where screens get the Steam Deck and Linux feature's state. The app hosts provide the real repository; the default is
 * switched off, so previews and screen tests show nothing of the feature and need no DI.
 */
val LocalDeviceRatings = staticCompositionLocalOf<DeviceRatingsRepository> { NoDeviceRatings }

private object NoDeviceRatings : DeviceRatingsRepository {
    override fun observeEnabled(): Flow<Boolean> = flowOf(false)
    override fun isEnabled(): Boolean = false
    override fun observeMyDevices(): Flow<Set<ValveDevice>> = flowOf(emptySet())
    override suspend fun getMyDevices(): Set<ValveDevice> = emptySet()
    override fun observeDevicesAnswered(): Flow<Boolean> = flowOf(false)
    override suspend fun setMyDevices(devices: Set<ValveDevice>) = Unit
    override fun observeOnlyWorking(): Flow<Boolean> = flowOf(false)
    override suspend fun setOnlyWorking(on: Boolean) = Unit
    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = emptyMap()
    override suspend fun getChecks(gameId: String): DeviceChecks? = null
}

/** The feature's state for the whole screen tree: whether it shows, and the user's devices. */
@Immutable
data class DeviceFeature(
    val enabled: Boolean = false,
    val myDevices: Set<ValveDevice> = emptySet(),
    /** The user has answered "which devices" (picked some, or none). */
    val answered: Boolean = false,
)

/** The [DeviceFeature] below a [ProvideDeviceFeature]; off by default. */
val LocalDeviceFeature = compositionLocalOf { DeviceFeature() }

/** Collects the feature's state once, at the app's root, for every row and screen below. */
@Composable
fun ProvideDeviceFeature(content: @Composable () -> Unit) {
    val repository = LocalDeviceRatings.current
    val enabled by remember(repository) { repository.observeEnabled() }.collectAsState(initial = false)
    val devices by remember(repository) { repository.observeMyDevices() }.collectAsState(initial = emptySet())
    val answered by remember(repository) { repository.observeDevicesAnswered() }.collectAsState(initial = false)
    CompositionLocalProvider(LocalDeviceFeature provides DeviceFeature(enabled, devices, answered), content = content)
}

/** One chip on a row: a picked device the game works on, and whether it is Valve's top rating there. */
@Immutable
data class DeviceChip(val device: ValveDevice, val top: Boolean)

/** The chips for [ratings] on [feature]'s devices; none while the feature is off or nothing works. */
fun deviceChipsFor(ratings: DeviceRatings?, feature: DeviceFeature): List<DeviceChip> {
    if (!feature.enabled || ratings == null) return emptyList()
    return ratings.worksOn(feature.myDevices).map { device -> DeviceChip(device, ratings.ratingFor(device).isTop(device)) }
}

/** The chips for [gameId]'s row, from these signals and the feature's state. */
@Composable
fun Map<String, GameSignals>.deviceChips(gameId: String?): List<DeviceChip> =
    deviceChipsFor(gameId?.let { this[it] }?.devices, LocalDeviceFeature.current)

/** Valve's top rating on [device]: Verified, or for SteamOS / Linux, Compatible (which arrives as Playable). */
fun DeviceRating.isTop(device: ValveDevice): Boolean =
    this == DeviceRating.Verified || (device == ValveDevice.SteamOsLinux && this == DeviceRating.Playable)

/** The device's full name, e.g. "Steam Deck", "SteamOS / Linux". */
fun ValveDevice.nameRes(): StringResource = when (this) {
    ValveDevice.SteamDeck -> Res.string.device_name_deck
    ValveDevice.SteamOsLinux -> Res.string.device_name_steamos
    ValveDevice.SteamMachine -> Res.string.device_name_machine
    ValveDevice.SteamFrame -> Res.string.device_name_frame
}

/** The device's short chip name, e.g. "Deck". */
private fun ValveDevice.chipRes(): StringResource = when (this) {
    ValveDevice.SteamDeck -> Res.string.device_chip_deck
    ValveDevice.SteamOsLinux -> Res.string.device_chip_steamos
    ValveDevice.SteamMachine -> Res.string.device_chip_machine
    ValveDevice.SteamFrame -> Res.string.device_chip_frame
}

/** Valve's word for [this] rating on [device]: "Verified", "Playable", "Compatible" (SteamOS), "Unsupported", "Not rated". */
fun DeviceRating.labelRes(device: ValveDevice): StringResource = when (this) {
    DeviceRating.Verified -> Res.string.device_rating_verified
    DeviceRating.Playable -> if (device == ValveDevice.SteamOsLinux) Res.string.device_rating_compatible else Res.string.device_rating_playable
    DeviceRating.Unsupported -> Res.string.device_rating_unsupported
    DeviceRating.NotTested -> Res.string.device_rating_not_tested
}

/**
 * Small marks, one per picked device the game works on: Steam's check and "Deck" for Valve's top rating, its "i" and
 * "Deck" for Playable.
 * Visual only: rows add [deviceChipsContentSuffix] to their spoken description.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeviceChipRow(chips: List<DeviceChip>, modifier: Modifier = Modifier) {
    if (chips.isEmpty()) return
    // Steam's own marks, which Deck owners know from the store: a check for Verified (Compatible on SteamOS), an "i"
    // for Playable, each before the device's short name. They wrap to a second line when the row is narrow, and
    // the icon is sized in sp so it grows with the text.
    val style = MaterialTheme.typography.labelSmall
    val iconSize = with(LocalDensity.current) { 13.sp.toDp() }
    val playable = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) playableMarkDark else playableMarkLight
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small + GameDealsCustomTheme.spacing.extraSmall),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        chips.forEach { chip ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = if (chip.top) Icons.Filled.CheckCircle else Icons.Filled.Info,
                    contentDescription = null,
                    tint = if (chip.top) MaterialTheme.colorScheme.primary else playable,
                    modifier = Modifier.size(iconSize),
                )
                Text(
                    text = stringResource(chip.device.chipRes()),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The chips' spoken form for a row's description, e.g. ", Verified on Steam Deck, Compatible on SteamOS / Linux". */
@Composable
fun deviceChipsContentSuffix(chips: List<DeviceChip>): String = buildString {
    for (chip in chips) {
        val rating = when {
            !chip.top -> Res.string.device_rating_playable
            chip.device == ValveDevice.SteamOsLinux -> Res.string.device_rating_compatible
            else -> Res.string.device_rating_verified
        }
        append(", ")
        append(stringResource(Res.string.device_spoken_works, stringResource(rating), stringResource(chip.device.nameRes())))
    }
}

/** A checkbox per pickable device; [onChange] gets the new set. Used by My devices, the game page and onboarding. */
@Composable
fun MyDevicesPicker(selected: Set<ValveDevice>, onChange: (Set<ValveDevice>) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier) {
        ValveDevice.pickable.forEach { device ->
            val checked = device in selected
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .toggleable(value = checked, role = Role.Checkbox) { on -> onChange(if (on) selected + device else selected - device) }
                    .padding(vertical = GameDealsCustomTheme.spacing.extraSmall),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
            ) {
                Checkbox(checked = checked, onCheckedChange = null)
                Text(stringResource(device.nameRes()), style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/**
 * "Where do you play?": the device picker in a bottom sheet, saving to My devices. "None of these" saves an empty
 * choice, which also stops the prompts that open this sheet.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MyDevicesSheet(onDismiss: () -> Unit) {
    val repository = LocalDeviceRatings.current
    val feature = LocalDeviceFeature.current
    var selected by remember { mutableStateOf(feature.myDevices) }
    val scope = rememberCoroutineScope()
    // Opens at full height: half height hid Save and "None of these" below the edge on an iPhone SE (and at large text).
    // The picker scrolls if even the full height can't hold it.
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) { KeepAppTextScale {
        MyDevicesSheetContent(
            selected = selected,
            onChange = { selected = it },
            onNone = { scope.launch { repository.setMyDevices(emptySet()); onDismiss() } },
            onSave = { scope.launch { repository.setMyDevices(selected); onDismiss() } },
            modifier = Modifier.verticalScroll(rememberScrollState()),
        )
    }}
}

/** What [MyDevicesSheet] shows: the title, why it asks, the picker and its two buttons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MyDevicesSheetContent(
    selected: Set<ValveDevice>,
    onChange: (Set<ValveDevice>) -> Unit,
    onNone: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .padding(horizontal = GameDealsCustomTheme.spacing.large)
            .padding(bottom = GameDealsCustomTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        Text(stringResource(Res.string.device_picker_title), style = MaterialTheme.typography.titleLarge)
        Text(stringResource(Res.string.device_picker_body), style = MaterialTheme.typography.bodyMedium)
        MyDevicesPicker(selected = selected, onChange = onChange)
        // Side by side at the end; at large text on a narrow phone Save moves under "None of these" rather than being
        // squeezed to a letter a line.
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small, Alignment.End),
            verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        ) {
            TextButton(onClick = onNone) {
                Text(stringResource(Res.string.device_picker_none))
            }
            Button(onClick = onSave) {
                Text(stringResource(Res.string.device_picker_save))
            }
        }
    }
}

/** What the Deals tab's "works on my devices" switch does to a list right now. */
@Immutable
data class DeviceFilterState(
    /** The switch is on (it may still do nothing without devices or while the feature is off). */
    val switchOn: Boolean = false,
    /** The switch is on, the feature is on and the user has devices: games are being filtered. */
    val active: Boolean = false,
    /** Games Valve rated Unsupported on every one of the user's devices. Only these are ever hidden. */
    val hidden: Set<String> = emptySet(),
    /** Filtering, but no listed game has had ratings for a while: nothing can be hidden, and the user should know. */
    val ratingsMissing: Boolean = false,
)

/**
 * The Deals tab's device filter for [gameIds]: hides a game only when Valve rated it Unsupported on every one of the
 * user's devices, using the ratings in [signals] or, before they arrive, the ones this phone saw before. A game
 * without known ratings (not rated, not loaded, failed, offline) is never hidden.
 */
@Composable
fun rememberDeviceFilter(gameIds: List<String>, signals: Map<String, GameSignals>): DeviceFilterState {
    val feature = LocalDeviceFeature.current
    val repository = LocalDeviceRatings.current
    val switchOn by remember(repository) { repository.observeOnlyWorking() }.collectAsState(initial = false)
    val active = feature.enabled && switchOn && feature.myDevices.isNotEmpty()
    val ids = remember(gameIds) { gameIds.distinct() }
    val known by produceState(emptyMap<String, DeviceRatings>(), repository, ids, active) {
        value = if (active && ids.isNotEmpty()) repository.knownRatings(ids) else emptyMap()
    }
    val hidden = remember(active, ids, signals, known, feature.myDevices) {
        if (!active) emptySet()
        else ids.filter { id -> (signals[id]?.devices ?: known[id])?.unsupportedOnAll(feature.myDevices) == true }.toSet()
    }
    val anyRated = ids.any { signals[it]?.devices != null || it in known }
    var missing by remember { mutableStateOf(false) }
    LaunchedEffect(active, anyRated, ids.isEmpty()) {
        missing = false
        if (active && !anyRated && ids.isNotEmpty()) {
            delay(RATINGS_GRACE_MS)
            missing = true
        }
    }
    return DeviceFilterState(switchOn = switchOn, active = active, hidden = hidden, ratingsMissing = active && missing && !anyRated)
}

/** How long a filtered list may show no ratings at all before it says ratings aren't loading. */
private const val RATINGS_GRACE_MS = 4_000L
