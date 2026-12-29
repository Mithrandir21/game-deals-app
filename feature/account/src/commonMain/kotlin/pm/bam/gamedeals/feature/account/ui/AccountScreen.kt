package pm.bam.gamedeals.feature.account.ui

import pm.bam.gamedeals.common.ui.components.BreakableText
import pm.bam.gamedeals.common.ui.components.breakAfterHyphens
import pm.bam.gamedeals.common.ui.components.SwitchListItem
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.viewmodel.koinViewModel
import pm.bam.gamedeals.common.ui.home.StatCard
import pm.bam.gamedeals.common.ui.home.StatCardRow
import pm.bam.gamedeals.common.ui.platform.LocalPlatformActions
import pm.bam.gamedeals.common.ui.platform.rememberNotificationPermissionGranted
import pm.bam.gamedeals.common.ui.platform.rememberNotificationPermissionRequester
import pm.bam.gamedeals.common.ui.shell.TabSnackbarHost
import pm.bam.gamedeals.common.ui.shell.shellBottomClearance
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.domain.models.ThemeMode
import pm.bam.gamedeals.feature.account.generated.resources.Res
import pm.bam.gamedeals.feature.account.generated.resources.account_linked_steam_connected
import pm.bam.gamedeals.feature.account.generated.resources.account_reconnect_action
import pm.bam.gamedeals.feature.account.generated.resources.account_reconnect_body
import pm.bam.gamedeals.feature.account.generated.resources.account_reconnect_title
import pm.bam.gamedeals.feature.account.generated.resources.account_row_followed_series
import pm.bam.gamedeals.feature.account.generated.resources.account_row_how_it_works
import pm.bam.gamedeals.feature.account.generated.resources.account_row_ignored
import pm.bam.gamedeals.feature.account.generated.resources.account_row_linked
import pm.bam.gamedeals.feature.account.generated.resources.account_notification_open_settings
import pm.bam.gamedeals.feature.account.generated.resources.account_notification_permission_denied
import pm.bam.gamedeals.feature.account.generated.resources.account_row_notes
import pm.bam.gamedeals.feature.account.generated.resources.account_row_notification_delivery
import pm.bam.gamedeals.feature.account.generated.resources.account_row_notification_delivery_desc
import pm.bam.gamedeals.feature.account.generated.resources.account_row_mature
import pm.bam.gamedeals.feature.account.generated.resources.account_row_mature_desc
import pm.bam.gamedeals.feature.account.generated.resources.account_row_mature_switch_description
import pm.bam.gamedeals.feature.account.generated.resources.account_row_notifications
import pm.bam.gamedeals.feature.account.generated.resources.account_row_privacy_policy
import pm.bam.gamedeals.feature.account.generated.resources.account_row_region
import pm.bam.gamedeals.feature.account.generated.resources.account_row_theme
import pm.bam.gamedeals.common.ui.devices.LocalDeviceFeature
import pm.bam.gamedeals.common.ui.devices.MyDevicesSheet
import pm.bam.gamedeals.common.ui.devices.nameRes
import pm.bam.gamedeals.feature.account.generated.resources.account_row_my_devices
import pm.bam.gamedeals.feature.account.generated.resources.account_row_my_devices_none
import pm.bam.gamedeals.feature.account.generated.resources.account_row_my_devices_none_computers
import pm.bam.gamedeals.feature.account.generated.resources.account_row_my_devices_not_set
import pm.bam.gamedeals.feature.account.generated.resources.account_row_website_settings
import pm.bam.gamedeals.feature.account.generated.resources.account_row_website_settings_desc
import pm.bam.gamedeals.feature.account.generated.resources.account_section_app
import pm.bam.gamedeals.feature.account.generated.resources.account_section_connections
import pm.bam.gamedeals.feature.account.generated.resources.account_section_discovery
import pm.bam.gamedeals.feature.account.generated.resources.account_section_library
import pm.bam.gamedeals.feature.account.generated.resources.account_section_website
import pm.bam.gamedeals.feature.account.generated.resources.account_sign_in
import pm.bam.gamedeals.feature.account.generated.resources.account_sign_in_error
import pm.bam.gamedeals.feature.account.generated.resources.account_sign_in_error_retry
import pm.bam.gamedeals.feature.account.generated.resources.account_sign_out
import pm.bam.gamedeals.feature.account.generated.resources.account_signed_in
import pm.bam.gamedeals.feature.account.generated.resources.account_signed_in_as
import pm.bam.gamedeals.feature.account.generated.resources.account_signed_out_body
import pm.bam.gamedeals.feature.account.generated.resources.account_signed_out_title
import pm.bam.gamedeals.feature.account.generated.resources.account_stat_collected
import pm.bam.gamedeals.feature.account.generated.resources.account_stat_waitlisted
import pm.bam.gamedeals.feature.account.ui.AccountViewModel.AccountScreenData

/** The ITAD website settings page — for the shop/persona/notification-rule options the API can't reach (#276). */
private const val ITAD_SETTINGS_URL = "https://isthereanydeal.com/settings/"
private const val PRIVACY_POLICY_URL = "https://bam.pm/privacy_policy.txt"

@Composable
internal fun AccountScreen(
    onOpenWaitlist: () -> Unit = {},
    onOpenCollection: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenIgnored: () -> Unit = {},
    onOpenMyNotes: () -> Unit = {},
    onOpenFollowedSeries: () -> Unit = {},
    onOpenLinkedAccounts: () -> Unit = {},
    onOpenWebsite: (url: String) -> Unit = {},
    onReplayOnboarding: () -> Unit = {},
    onOpenDebug: () -> Unit = {},
    viewModel: AccountViewModel = koinViewModel(),
) {
    val data by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val loginError = stringResource(Res.string.account_sign_in_error)
    val loginRetry = stringResource(Res.string.account_sign_in_error_retry)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                AccountViewModel.AccountUiEvent.LoginError -> {
                    val result = snackbarHostState.showSnackbar(message = loginError, actionLabel = loginRetry)
                    if (result == SnackbarResult.ActionPerformed) viewModel.onLogin()
                }
            }
        }
    }

    AccountScreenContent(
        data = data,
        countries = viewModel.countries,
        snackbarHostState = snackbarHostState,
        onLogin = viewModel::onLogin,
        onLogout = viewModel::onLogout,
        onCountrySelected = viewModel::onCountrySelected,
        onSetMature = viewModel::onSetMatureOptIn,
        onSetTheme = viewModel::onSetThemeMode,
        onOpenWaitlist = onOpenWaitlist,
        onOpenCollection = onOpenCollection,
        onOpenNotifications = onOpenNotifications,
        onOpenIgnored = onOpenIgnored,
        onOpenMyNotes = onOpenMyNotes,
        onOpenFollowedSeries = onOpenFollowedSeries,
        onOpenLinkedAccounts = onOpenLinkedAccounts,
        onOpenWebsite = onOpenWebsite,
        onReplayOnboarding = onReplayOnboarding,
        onOpenDebug = onOpenDebug,
    )
}

@Composable
private fun AccountScreenContent(
    data: AccountScreenData,
    countries: ImmutableList<Country>,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    onLogin: () -> Unit,
    onLogout: () -> Unit,
    onCountrySelected: (Country) -> Unit,
    onSetMature: (Boolean) -> Unit,
    onSetTheme: (ThemeMode) -> Unit,
    onOpenWaitlist: () -> Unit,
    onOpenCollection: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenIgnored: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onOpenFollowedSeries: () -> Unit,
    onOpenLinkedAccounts: () -> Unit,
    onOpenWebsite: (url: String) -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenDebug: () -> Unit,
) {
    var showRegionPicker by rememberSaveable { mutableStateOf(false) }
    var showThemePicker by rememberSaveable { mutableStateOf(false) }
    val onOpenRegion = { showRegionPicker = true }
    val onOpenTheme = { showThemePicker = true }
    val onOpenPrivacyPolicy = { onOpenWebsite(PRIVACY_POLICY_URL) }
    val regionName = data.selectedCountry?.let { "${it.name} (${it.priceNote})" }
    val themeName = themeModeLabel(data.themeMode)

    // The app shell owns the top bar + bottom nav and provides outer padding; zero this Scaffold's
    // insets so its content isn't double-inset under the shell (mirrors HomeScreenContent). It exists
    // purely to host the snackbar — the hub keeps managing its own nav-bar inset via accountListPadding.
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { TabSnackbarHost(hostState = snackbarHostState) },
    ) { innerPadding: PaddingValues ->
    Box(modifier = Modifier.padding(innerPadding)) {
        if (!data.loggedIn) {
            LoggedOutContent(
                loggingIn = data.loggingIn,
                onLogin = onLogin,
                onOpenFollowedSeries = onOpenFollowedSeries,
                regionName = regionName,
                onOpenRegion = onOpenRegion,
                themeName = themeName,
                onOpenTheme = onOpenTheme,
                matureOptIn = data.matureOptIn,
                onSetMature = onSetMature,
                onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                onReplayOnboarding = onReplayOnboarding,
                onOpenDebug = onOpenDebug,
            )
        } else {
            LoggedInContent(
                data = data,
                onLogout = onLogout,
                // Reconnect re-runs the same OAuth flow as a fresh sign-in; on success the token is
                // re-stamped with the current scope version and the banner disappears.
                onReconnect = onLogin,
                onOpenWaitlist = onOpenWaitlist,
                onOpenCollection = onOpenCollection,
                onOpenNotifications = onOpenNotifications,
                onOpenIgnored = onOpenIgnored,
                onOpenMyNotes = onOpenMyNotes,
                onOpenFollowedSeries = onOpenFollowedSeries,
                onOpenLinkedAccounts = onOpenLinkedAccounts,
                onOpenRegion = onOpenRegion,
                regionName = regionName,
                themeName = themeName,
                onOpenTheme = onOpenTheme,
                matureOptIn = data.matureOptIn,
                onSetMature = onSetMature,
                onOpenPrivacyPolicy = onOpenPrivacyPolicy,
                onOpenWebsite = { onOpenWebsite(ITAD_SETTINGS_URL) },
                onReplayOnboarding = onReplayOnboarding,
                onOpenDebug = onOpenDebug,
            )
        }

        if (showRegionPicker) {
            RegionPickerSheet(
                countries = countries,
                selectedId = data.selectedCountry?.id,
                onSelect = { onCountrySelected(it); showRegionPicker = false },
                onDismiss = { showRegionPicker = false },
            )
        }

        if (showThemePicker) {
            ThemePickerSheet(
                selected = data.themeMode,
                onSelect = { onSetTheme(it); showThemePicker = false },
                onDismiss = { showThemePicker = false },
            )
        }
    }
    }
}

/**
 * Content padding for the hub's scrolling list. The app shell deliberately hands tab screens a zero bottom
 * inset (its hide-on-scroll bottom bar would otherwise leave a gap when it slides away — see
 * AppShellScaffold), so we reserve the system navigation-bar inset ourselves as bottom padding. Without it
 * the last row (Website settings / How it works) scrolls under the gesture pill / device nav bar.
 */
@Composable
private fun accountListPadding(): PaddingValues {
    val edge = GameDealsCustomTheme.spacing.large
    return PaddingValues(start = edge, top = edge, end = edge, bottom = edge + shellBottomClearance())
}

@Composable
private fun LoggedOutContent(
    loggingIn: Boolean,
    onLogin: () -> Unit,
    onOpenFollowedSeries: () -> Unit,
    regionName: String?,
    onOpenRegion: () -> Unit,
    themeName: String,
    onOpenTheme: () -> Unit,
    matureOptIn: Boolean,
    onSetMature: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenDebug: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = accountListPadding(),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        item { SignInCard(loggingIn = loggingIn, onLogin = onLogin) }
        // Following series needs no ITAD account, so it's reachable signed-out alongside the app prefs.
        item { SectionHeader(stringResource(Res.string.account_section_discovery)) }
        item { HubRow(label = stringResource(Res.string.account_row_followed_series), onClick = onOpenFollowedSeries) }
        item { SectionHeader(stringResource(Res.string.account_section_app)) }
        item { HubRow(label = stringResource(Res.string.account_row_theme), subtitle = themeName, onClick = onOpenTheme) }
        item { MyDevicesRow() }
        item { HubRow(label = stringResource(Res.string.account_row_region), subtitle = regionName, onClick = onOpenRegion) }
        item { MatureContentRow(checked = matureOptIn, onCheckedChange = onSetMature) }
        item { HubRow(label = stringResource(Res.string.account_row_privacy_policy), onClick = onOpenPrivacyPolicy) }
        item { HubRow(label = stringResource(Res.string.account_row_how_it_works), onClick = onReplayOnboarding) }
        // Debug builds only; renders nothing in release (see DebugEntryRow).
        item { DebugEntryRow(onClick = onOpenDebug) }
    }
}

@Composable
private fun SignInCard(loggingIn: Boolean, onLogin: () -> Unit) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(GameDealsCustomTheme.spacing.large)) {
            Text(
                text = stringResource(Res.string.account_signed_out_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.account_signed_out_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(vertical = GameDealsCustomTheme.spacing.medium),
            )
            if (loggingIn) {
                CircularProgressIndicator()
            } else {
                Button(onClick = onLogin, modifier = Modifier.align(Alignment.End)) {
                    BreakableText(stringResource(Res.string.account_sign_in), textAlign = TextAlign.Center)
                }
            }
        }
    }
}

@Composable
private fun LoggedInContent(
    data: AccountScreenData,
    onLogout: () -> Unit,
    onReconnect: () -> Unit,
    onOpenWaitlist: () -> Unit,
    onOpenCollection: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenIgnored: () -> Unit,
    onOpenMyNotes: () -> Unit,
    onOpenFollowedSeries: () -> Unit,
    onOpenLinkedAccounts: () -> Unit,
    onOpenRegion: () -> Unit,
    regionName: String?,
    themeName: String,
    onOpenTheme: () -> Unit,
    matureOptIn: Boolean,
    onSetMature: (Boolean) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    onOpenWebsite: () -> Unit,
    onReplayOnboarding: () -> Unit,
    onOpenDebug: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = accountListPadding(),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
    ) {
        item { ProfileHeader(username = data.username, onLogout = onLogout) }

        if (data.needsReconnect) {
            item { ReconnectBanner(loggingIn = data.loggingIn, onReconnect = onReconnect) }
        }

        item { SectionHeader(stringResource(Res.string.account_section_library)) }
        item {
            val waitlisted = stringResource(Res.string.account_stat_waitlisted)
            val collected = stringResource(Res.string.account_stat_collected)
            StatCardRow(labels = listOf(waitlisted, collected)) { cardModifier, iconAbove ->
                StatCard(
                    label = waitlisted,
                    value = data.waitlistCount.toString(),
                    icon = Icons.Filled.Bookmark,
                    onClick = onOpenWaitlist,
                    modifier = cardModifier,
                    iconAbove = iconAbove,
                )
                StatCard(
                    label = collected,
                    value = data.collectionCount.toString(),
                    icon = Icons.Filled.LibraryAddCheck,
                    onClick = onOpenCollection,
                    modifier = cardModifier,
                    iconAbove = iconAbove,
                )
            }
        }

        item { SectionHeader(stringResource(Res.string.account_section_discovery)) }
        item { HubRow(label = stringResource(Res.string.account_row_notifications), badgeCount = data.unreadGames, onClick = onOpenNotifications) }
        item { NotificationDeliveryRow() }
        item { HubRow(label = stringResource(Res.string.account_row_ignored), onClick = onOpenIgnored) }
        item { HubRow(label = stringResource(Res.string.account_row_notes), onClick = onOpenMyNotes) }
        item { HubRow(label = stringResource(Res.string.account_row_followed_series), onClick = onOpenFollowedSeries) }

        item { SectionHeader(stringResource(Res.string.account_section_connections)) }
        item {
            HubRow(
                label = stringResource(Res.string.account_row_linked),
                subtitle = if (data.linkedSteam) stringResource(Res.string.account_linked_steam_connected) else null,
                onClick = onOpenLinkedAccounts,
            )
        }

        item { SectionHeader(stringResource(Res.string.account_section_app)) }
        item { HubRow(label = stringResource(Res.string.account_row_theme), subtitle = themeName, onClick = onOpenTheme) }
        item { MyDevicesRow() }
        item { HubRow(label = stringResource(Res.string.account_row_region), subtitle = regionName, onClick = onOpenRegion) }
        item { MatureContentRow(checked = matureOptIn, onCheckedChange = onSetMature) }
        item { HubRow(label = stringResource(Res.string.account_row_privacy_policy), onClick = onOpenPrivacyPolicy) }
        item { HubRow(label = stringResource(Res.string.account_row_how_it_works), onClick = onReplayOnboarding) }
        // Debug builds only; renders nothing in release (see DebugEntryRow).
        item { DebugEntryRow(onClick = onOpenDebug) }

        item { SectionHeader(stringResource(Res.string.account_section_website)) }
        item {
            HubRow(
                label = stringResource(Res.string.account_row_website_settings),
                subtitle = stringResource(Res.string.account_row_website_settings_desc),
                onClick = onOpenWebsite,
            )
        }
    }
}

@Composable
private fun ProfileHeader(username: String, onLogout: () -> Unit) {
    // A login that outlived a failed profile fetch has no name to show — "Signed in as " with a
    // blank tail reads as a bug. AccountRepository.refreshUsernameIfMissing backfills it later.
    val text = if (username.isBlank()) stringResource(Res.string.account_signed_in) else stringResource(Res.string.account_signed_in_as, username)
    val signOut = stringResource(Res.string.account_sign_out)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        // Large text: with less than a short phrase's room beside the button, the button goes under the name.
        val buttonRoom = rememberTextWidth(signOut, MaterialTheme.typography.labelLarge) + HEADER_BUTTON_PADDING
        val stacked = maxWidth - HEADER_ICON - GameDealsCustomTheme.spacing.medium - buttonRoom <
            rememberTextWidth(HEADER_TEXT_SAMPLE, MaterialTheme.typography.titleMedium)
        val name: @Composable (Modifier) -> Unit = { nameModifier ->
            Row(modifier = nameModifier, verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.AccountCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(HEADER_ICON),
                )
                Text(
                    text = text,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = GameDealsCustomTheme.spacing.medium)
                        .semantics { heading() },
                )
            }
        }
        if (stacked) {
            Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                name(Modifier.fillMaxWidth())
                OutlinedButton(onClick = onLogout) { Text(signOut) }
            }
        } else {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                name(Modifier.weight(1f))
                OutlinedButton(onClick = onLogout) { Text(signOut) }
            }
        }
    }
}

private val HEADER_ICON = 48.dp

/** A button's horizontal padding around its label (Material's outlined button). */
private val HEADER_BUTTON_PADDING = 48.dp
private const val HEADER_TEXT_SAMPLE = "Connected as"

@Composable
private fun ReconnectBanner(loggingIn: Boolean, onReconnect: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
            contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
        ),
    ) {
        Column(modifier = Modifier.padding(GameDealsCustomTheme.spacing.large)) {
            Text(
                text = stringResource(Res.string.account_reconnect_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.account_reconnect_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = GameDealsCustomTheme.spacing.extraSmall),
            )
            Button(
                onClick = onReconnect,
                enabled = !loggingIn,
                modifier = Modifier
                    .align(Alignment.End)
                    .padding(top = GameDealsCustomTheme.spacing.medium),
            ) {
                if (loggingIn) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                } else {
                    Text(stringResource(Res.string.account_reconnect_action))
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier
            .padding(top = GameDealsCustomTheme.spacing.small)
            .semantics { heading() },
    )
}

/**
 * Background-alerts opt-in toggle (background-notifications feature, Phase D). Self-contained: pulls its
 * own [NotificationSettingsViewModel] + the platform permission requester. Flipping on requests the OS
 * notification permission and only enables on grant; a denial leaves it off with an inline rationale.
 *
 * The switch reflects the *effective* state — opt-in AND a live OS permission — so a permission revoked in
 * system settings reads as off (with the blocked rationale) rather than falsely "on"; flipping back on
 * re-requests and re-arms.
 */
@Composable
private fun NotificationDeliveryRow(
    viewModel: NotificationSettingsViewModel = koinViewModel(),
) {
    val enabled by viewModel.enabled.collectAsStateWithLifecycle()
    val permissionGranted = rememberNotificationPermissionGranted()
    val permissionRequester = rememberNotificationPermissionRequester()
    val platformActions = LocalPlatformActions.current
    var permissionDenied by rememberSaveable { mutableStateOf(false) }

    val blocked = backgroundAlertsBlocked(optedIn = enabled, permissionGranted = permissionGranted, permissionDenied = permissionDenied)

    SwitchListItem(
        headline = { Text(stringResource(Res.string.account_row_notification_delivery)) },
        supporting = {
            if (blocked) {
                // The in-app prompt won't reappear once blocked, so offer a direct jump to OS settings.
                Column {
                    Text(stringResource(Res.string.account_notification_permission_denied))
                    TextButton(
                        onClick = { platformActions.openAppNotificationSettings() },
                        contentPadding = PaddingValues(vertical = GameDealsCustomTheme.spacing.extraSmall),
                    ) {
                        Text(stringResource(Res.string.account_notification_open_settings))
                    }
                }
            } else {
                Text(breakAfterHyphens(stringResource(Res.string.account_row_notification_delivery_desc)))
            }
        },
        switch = {
            Switch(
                checked = backgroundAlertsActive(optedIn = enabled, permissionGranted = permissionGranted),
                onCheckedChange = { checked ->
                    if (checked) {
                        permissionRequester.request { granted ->
                            permissionDenied = !granted
                            if (granted) viewModel.onEnable()
                        }
                    } else {
                        permissionDenied = false
                        viewModel.onDisable()
                    }
                },
            )
        },
    )
}

/**
 * The single app-wide "show adult titles" opt-in (moved out of the Deals & Bundles filters). Flipping it
 * persists via [AccountViewModel.onSetMatureOptIn]; both lists react to the shared preference.
 */
@Composable
private fun MatureContentRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val switchCd = stringResource(Res.string.account_row_mature_switch_description)
    SwitchListItem(
        headline = { Text(stringResource(Res.string.account_row_mature)) },
        supporting = { Text(breakAfterHyphens(stringResource(Res.string.account_row_mature_desc))) },
        switch = {
            Switch(
                modifier = Modifier.semantics { contentDescription = switchCd },
                checked = checked,
                onCheckedChange = onCheckedChange,
            )
        },
    )
}

@Composable
private fun HubRow(
    label: String,
    subtitle: String? = null,
    badgeCount: Int = 0,
    onClick: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(role = Role.Button, onClick = onClick),
        headlineContent = { Text(label) },
        supportingContent = subtitle?.let { { Text(it) } },
        trailingContent = if (badgeCount > 0) {
            { Badge { Text(badgeCount.toString()) } }
        } else {
            null
        },
    )
}

private val previewCountries = persistentListOf(
    Country("US", "United States", "USD"),
    Country("GB", "United Kingdom", "GBP"),
)

@Composable
private fun AccountScreenContentPreview(data: AccountScreenData) {
    GameDealsTheme {
        AccountScreenContent(
            data = data,
            countries = previewCountries,
            onLogin = {},
            onLogout = {},
            onCountrySelected = {},
            onSetMature = {},
            onSetTheme = {},
            onOpenWaitlist = {},
            onOpenCollection = {},
            onOpenNotifications = {},
            onOpenIgnored = {},
            onOpenMyNotes = {},
            onOpenFollowedSeries = {},
            onOpenLinkedAccounts = {},
            onOpenWebsite = {},
            onReplayOnboarding = {},
            onOpenDebug = {},
        )
    }
}

@Preview
@Composable
private fun AccountScreen_LoggedOut_Preview() {
    AccountScreenContentPreview(
        AccountScreenData(loggedIn = false, selectedCountry = Country("US", "United States", "USD")),
    )
}

@Preview
@Composable
private fun AccountScreen_LoggedIn_Preview() {
    AccountScreenContentPreview(
        AccountScreenData(
            loggedIn = true,
            username = "alice",
            waitlistCount = 12,
            collectionCount = 34,
            unreadGames = 3,
            linkedSteam = true,
            selectedCountry = Country("US", "United States", "USD"),
            matureOptIn = true,
        ),
    )
}

/**
 * "My devices" for the Steam Deck and Linux feature: which devices the user plays on, picked in the shared
 * "Where do you play?" sheet. Hidden while the feature is switched off.
 */
@Composable
private fun MyDevicesRow() {
    val feature = LocalDeviceFeature.current
    if (!feature.enabled) return
    var picking by rememberSaveable { mutableStateOf(false) }
    val names = feature.choices.filter { it in feature.myDevices }.map { stringResource(it.nameRes(feature.computers)) }
    val subtitle = when {
        names.isNotEmpty() -> names.joinToString(", ")
        feature.answered -> stringResource(if (feature.computers) Res.string.account_row_my_devices_none_computers else Res.string.account_row_my_devices_none)
        else -> stringResource(Res.string.account_row_my_devices_not_set)
    }
    HubRow(label = stringResource(Res.string.account_row_my_devices), subtitle = subtitle, onClick = { picking = true })
    if (picking) MyDevicesSheet(onDismiss = { picking = false })
}

