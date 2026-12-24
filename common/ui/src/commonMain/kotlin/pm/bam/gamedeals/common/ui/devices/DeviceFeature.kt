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
import androidx.compose.material.icons.filled.Computer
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
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_linux
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_linux_proton
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_mac
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_machine
import pm.bam.gamedeals.common.ui.generated.resources.device_chip_steamos
import pm.bam.gamedeals.common.ui.generated.resources.device_name_deck
import pm.bam.gamedeals.common.ui.generated.resources.device_name_frame
import pm.bam.gamedeals.common.ui.generated.resources.device_name_linux
import pm.bam.gamedeals.common.ui.generated.resources.device_name_mac
import pm.bam.gamedeals.common.ui.generated.resources.device_name_machine
import pm.bam.gamedeals.common.ui.generated.resources.device_name_steamos
import pm.bam.gamedeals.common.ui.generated.resources.device_name_steamos_only
import pm.bam.gamedeals.common.ui.generated.resources.device_name_windows
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_body
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_body_computers
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_none
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_save
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_steamos_other
import pm.bam.gamedeals.common.ui.generated.resources.device_picker_title
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_compatible
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_not_tested
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_playable
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_unsupported
import pm.bam.gamedeals.common.ui.generated.resources.device_rating_verified
import pm.bam.gamedeals.common.ui.generated.resources.device_spoken_linux
import pm.bam.gamedeals.common.ui.generated.resources.device_spoken_linux_proton
import pm.bam.gamedeals.common.ui.generated.resources.device_spoken_mac
import pm.bam.gamedeals.common.ui.generated.resources.device_spoken_works
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.playableMarkDark
import pm.bam.gamedeals.common.ui.theme.playableMarkLight
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating
import pm.bam.gamedeals.domain.models.DeviceRatings
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.models.PlayDevice
import pm.bam.gamedeals.domain.models.ValveDevice
import pm.bam.gamedeals.domain.models.counted
import pm.bam.gamedeals.domain.models.hasLinuxVersion
import pm.bam.gamedeals.domain.models.hasMacVersion
import pm.bam.gamedeals.domain.models.isMacOnly
import pm.bam.gamedeals.domain.models.runsOnNoneOf
import pm.bam.gamedeals.domain.repositories.devices.DeviceRatingsRepository

/**
 * Where screens get the Steam Deck and Linux feature's state. The app hosts provide the real repository; the default is
 * switched off, so previews and screen tests show nothing of the feature and need no DI.
 */
val LocalDeviceRatings = staticCompositionLocalOf<DeviceRatingsRepository> { NoDeviceRatings }

private object NoDeviceRatings : DeviceRatingsRepository {
    override fun observeEnabled(): Flow<Boolean> = flowOf(false)
    override fun isEnabled(): Boolean = false
    override fun observeComputersOffered(): Flow<Boolean> = flowOf(false)
    override fun areComputersOffered(): Boolean = false
    override fun observeMyDevices(): Flow<Set<PlayDevice>> = flowOf(emptySet())
    override suspend fun getMyDevices(): Set<PlayDevice> = emptySet()
    override fun observeDevicesAnswered(): Flow<Boolean> = flowOf(false)
    override suspend fun setMyDevices(devices: Set<PlayDevice>) = Unit
    override fun observeOnlyWorking(): Flow<Boolean> = flowOf(false)
    override suspend fun setOnlyWorking(on: Boolean) = Unit
    override fun observeMacDealsOnly(): Flow<Boolean> = flowOf(false)
    override suspend fun knownRatings(gameIds: Collection<String>): Map<String, DeviceRatings> = emptyMap()
    override suspend fun getChecks(gameId: String): DeviceChecks? = null
}

/** The feature's state for the whole screen tree: whether it shows, and the user's devices. */
@Immutable
data class DeviceFeature(
    val enabled: Boolean = false,
    val myDevices: Set<PlayDevice> = emptySet(),
    /** The user has answered "which devices" (picked some, or none). */
    val answered: Boolean = false,
    /** Windows PC, Mac and Linux PC are offered too, with their labels; otherwise only Valve's devices are. */
    val computers: Boolean = false,
) {
    /** What "Where do you play?" lists. */
    val choices: List<PlayDevice> get() = if (computers) PlayDevice.entries else PlayDevice.valveOnly
}

/** The [DeviceFeature] below a [ProvideDeviceFeature]; off by default. */
val LocalDeviceFeature = compositionLocalOf { DeviceFeature() }

/** Collects the feature's state once, at the app's root, for every row and screen below. */
@Composable
fun ProvideDeviceFeature(content: @Composable () -> Unit) {
    val repository = LocalDeviceRatings.current
    val enabled by remember(repository) { repository.observeEnabled() }.collectAsState(initial = false)
    val devices by remember(repository) { repository.observeMyDevices() }.collectAsState(initial = emptySet())
    val answered by remember(repository) { repository.observeDevicesAnswered() }.collectAsState(initial = false)
    val computers by remember(repository) { repository.observeComputersOffered() }.collectAsState(initial = false)
    CompositionLocalProvider(LocalDeviceFeature provides DeviceFeature(enabled, devices, answered, computers), content = content)
}

/** What a [DeviceChip] says about its device. */
enum class DeviceMark {
    /** Valve's top rating there: Verified, or for SteamOS, Compatible. */
    Top,

    /** Valve rates it Playable there. */
    Playable,

    /** The copy on sale has a version made for this system. */
    Version,

    /** No Linux version, but Valve rates the game Compatible on SteamOS, which runs Windows games as a Linux PC does. */
    Proton,
}

/** One chip on a row: a picked device the game works on, and how. */
@Immutable
data class DeviceChip(val device: PlayDevice, val mark: DeviceMark)

/**
 * The chips for a game with [ratings] on [feature]'s devices, in the picker's order; none while the feature is off or
 * nothing is known to work. Mac and Linux go by the [copy] in the deal the row shows. Windows PC never gets one: it would be
 * on every row.
 */
fun deviceChipsFor(ratings: DeviceRatings?, feature: DeviceFeature, copy: CopyPlatforms = CopyPlatforms.Unknown): List<DeviceChip> {
    if (!feature.enabled) return emptyList()
    return PlayDevice.entries.filter { it in feature.myDevices }.mapNotNull { device ->
        val mark = when (device) {
            PlayDevice.WindowsPc -> null
            PlayDevice.Mac -> DeviceMark.Version.takeIf { copy.hasMacVersion(ratings) }
            PlayDevice.LinuxPc -> when {
                copy.hasLinuxVersion(ratings) -> DeviceMark.Version
                // Someone who picked SteamOS too already has this same rating on the row, as "SteamOS".
                ratings?.steamOs?.works == true && PlayDevice.SteamOs !in feature.myDevices -> DeviceMark.Proton
                else -> null
            }
            else -> device.valve?.let { valve -> ratings?.ratingFor(valve)?.takeIf { it.works }?.let { if (it.isTop(valve)) DeviceMark.Top else DeviceMark.Playable } }
        }
        mark?.let { DeviceChip(device, it) }
    }
}

/** The chips for [gameId]'s row, from these signals, the feature's state and the [copy] in the deal the row shows. */
@Composable
fun Map<String, GameSignals>.deviceChips(gameId: String?, copy: CopyPlatforms = CopyPlatforms.Unknown): List<DeviceChip> =
    deviceChipsFor(gameId?.let { this[it] }?.devices, LocalDeviceFeature.current, copy)

/** Valve's top rating on [device]: Verified, or for SteamOS / Linux, Compatible (which arrives as Playable). */
fun DeviceRating.isTop(device: ValveDevice): Boolean =
    this == DeviceRating.Verified || (device == ValveDevice.SteamOsLinux && this == DeviceRating.Playable)

/** The device's full name, e.g. "Steam Deck". SteamOS is "SteamOS / Linux" while Linux PC isn't a choice of its own ([computers]). */
fun ValveDevice.nameRes(computers: Boolean): StringResource = when (this) {
    ValveDevice.SteamDeck -> Res.string.device_name_deck
    ValveDevice.SteamOsLinux -> if (computers) Res.string.device_name_steamos_only else Res.string.device_name_steamos
    ValveDevice.SteamMachine -> Res.string.device_name_machine
    ValveDevice.SteamFrame -> Res.string.device_name_frame
}

/** The device's full name, e.g. "Windows PC"; see [ValveDevice.nameRes]. */
fun PlayDevice.nameRes(computers: Boolean): StringResource = when (this) {
    PlayDevice.WindowsPc -> Res.string.device_name_windows
    PlayDevice.Mac -> Res.string.device_name_mac
    PlayDevice.LinuxPc -> Res.string.device_name_linux
    PlayDevice.SteamDeck -> ValveDevice.SteamDeck.nameRes(computers)
    PlayDevice.SteamOs -> ValveDevice.SteamOsLinux.nameRes(computers)
    PlayDevice.SteamMachine -> ValveDevice.SteamMachine.nameRes(computers)
}

/** The device's name in the picker, where "SteamOS" on its own would read as the Steam Deck too. */
private fun PlayDevice.pickerRes(computers: Boolean): StringResource =
    if (this == PlayDevice.SteamOs && computers) Res.string.device_picker_steamos_other else nameRes(computers)

/** The chip's short text, e.g. "Deck", "Mac"; null for a device that never gets a chip. */
private fun DeviceChip.textRes(): StringResource? = when (device) {
    PlayDevice.WindowsPc -> null
    PlayDevice.Mac -> Res.string.device_chip_mac
    PlayDevice.LinuxPc -> if (mark == DeviceMark.Version) Res.string.device_chip_linux else Res.string.device_chip_linux_proton
    PlayDevice.SteamDeck -> Res.string.device_chip_deck
    PlayDevice.SteamOs -> Res.string.device_chip_steamos
    PlayDevice.SteamMachine -> Res.string.device_chip_machine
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
 * "Deck" for Playable, and a computer with "Mac" or "Linux" for a version made for it.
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
            val text = chip.textRes() ?: return@forEach
            Row(
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    // Not Valve's check for a Mac or Linux version: the store says it exists, nobody tested it.
                    imageVector = when (chip.mark) {
                        DeviceMark.Top -> Icons.Filled.CheckCircle
                        DeviceMark.Playable, DeviceMark.Proton -> Icons.Filled.Info
                        DeviceMark.Version -> Icons.Filled.Computer
                    },
                    contentDescription = null,
                    tint = when (chip.mark) {
                        DeviceMark.Top -> MaterialTheme.colorScheme.primary
                        DeviceMark.Playable, DeviceMark.Proton -> playable
                        DeviceMark.Version -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(iconSize),
                )
                Text(
                    text = stringResource(text),
                    style = style,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** The chips' spoken form for a row's description, e.g. ", Mac version, Verified on Steam Deck, Compatible on SteamOS". */
@Composable
fun deviceChipsContentSuffix(chips: List<DeviceChip>): String {
    val computers = LocalDeviceFeature.current.computers
    return buildString {
        for (chip in chips) {
            append(", ")
            append(
                when (chip.mark) {
                    DeviceMark.Version -> stringResource(if (chip.device == PlayDevice.Mac) Res.string.device_spoken_mac else Res.string.device_spoken_linux)
                    DeviceMark.Proton -> stringResource(Res.string.device_spoken_linux_proton)
                    DeviceMark.Top, DeviceMark.Playable -> {
                        val rating = when {
                            chip.mark == DeviceMark.Playable -> Res.string.device_rating_playable
                            chip.device == PlayDevice.SteamOs -> Res.string.device_rating_compatible
                            else -> Res.string.device_rating_verified
                        }
                        stringResource(Res.string.device_spoken_works, stringResource(rating), stringResource(chip.device.nameRes(computers)))
                    }
                },
            )
        }
    }
}

/** A checkbox per device on offer; [onChange] gets the new set. Used by My devices, the game page and onboarding. */
@Composable
fun MyDevicesPicker(selected: Set<PlayDevice>, onChange: (Set<PlayDevice>) -> Unit, modifier: Modifier = Modifier) {
    val feature = LocalDeviceFeature.current
    Column(modifier = modifier) {
        feature.choices.forEach { device ->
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
                Text(stringResource(device.pickerRes(feature.computers)), style = MaterialTheme.typography.bodyLarge)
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
    selected: Set<PlayDevice>,
    onChange: (Set<PlayDevice>) -> Unit,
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
        Text(
            stringResource(if (LocalDeviceFeature.current.computers) Res.string.device_picker_body_computers else Res.string.device_picker_body),
            style = MaterialTheme.typography.bodyMedium,
        )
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
    /** Games known not to run on any of the user's devices ([runsOnNoneOf]). Only these are ever hidden. */
    val hidden: Set<String> = emptySet(),
    /** Filtering for Mac alone: IsThereAnyDeal sends only deals listed for Mac, so nothing is hidden here. */
    val macOnly: Boolean = false,
    /** Filtering, but no listed game has had ratings for a while: nothing can be hidden, and the user should know. */
    val ratingsMissing: Boolean = false,
)

/**
 * The Deals tab's device filter for [gameIds]: hides a game only when it is known not to run on any of the user's devices
 * ([runsOnNoneOf]), using the ratings in [signals] or, before they arrive, the ones this phone saw before, and the systems
 * its deal lists ([copies], by game id). A game without known ratings (not rated, not loaded, failed, offline) is never
 * hidden. Windows PC doesn't count, so with that alone nothing is filtered.
 */
@Composable
fun rememberDeviceFilter(
    gameIds: List<String>,
    signals: Map<String, GameSignals>,
    copies: Map<String, CopyPlatforms> = emptyMap(),
): DeviceFilterState {
    val feature = LocalDeviceFeature.current
    val repository = LocalDeviceRatings.current
    val switchOn by remember(repository) { repository.observeOnlyWorking() }.collectAsState(initial = false)
    val active = feature.enabled && switchOn && feature.myDevices.counted().isNotEmpty()
    val macOnly = active && feature.myDevices.isMacOnly()
    val ids = remember(gameIds) { gameIds.distinct() }
    val known by produceState(emptyMap<String, DeviceRatings>(), repository, ids, active) {
        value = if (active && ids.isNotEmpty()) repository.knownRatings(ids) else emptyMap()
    }
    val hidden = remember(active, ids, signals, known, copies, feature.myDevices) {
        if (!active) emptySet()
        else ids.filter { id ->
            (signals[id]?.devices ?: known[id])?.runsOnNoneOf(feature.myDevices, copies[id] ?: CopyPlatforms.Unknown) == true
        }.toSet()
    }
    val anyRated = ids.any { signals[it]?.devices != null || it in known }
    var missing by remember { mutableStateOf(false) }
    // Mac alone doesn't go by ratings, so missing ones change nothing for it.
    val needsRatings = active && !macOnly
    LaunchedEffect(needsRatings, anyRated, ids.isEmpty()) {
        missing = false
        if (needsRatings && !anyRated && ids.isNotEmpty()) {
            delay(RATINGS_GRACE_MS)
            missing = true
        }
    }
    return DeviceFilterState(
        switchOn = switchOn,
        active = active,
        hidden = hidden,
        macOnly = macOnly,
        ratingsMissing = needsRatings && missing && !anyRated,
    )
}

/** How long a filtered list may show no ratings at all before it says ratings aren't loading. */
private const val RATINGS_GRACE_MS = 4_000L
