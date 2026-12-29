package pm.bam.gamedeals.feature.onboarding.ui

import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import pm.bam.gamedeals.common.ui.components.BreakableText
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import pm.bam.gamedeals.common.ui.platform.LocalPlatformActions
import pm.bam.gamedeals.common.ui.platform.rememberNotificationPermissionGranted
import pm.bam.gamedeals.common.ui.platform.rememberNotificationPermissionRequester
import pm.bam.gamedeals.common.ui.scrollWithoutDraggingSheet
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.feature.onboarding.generated.resources.Res
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_back
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_discover_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_discover_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_done
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_next
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_decline
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_denied
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_enable
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_enabled
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_off
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_open_settings
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_page_indicator
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_region_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_region_change
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_region_picker_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_region_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_save_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_save_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_action
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_done_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_done_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_later
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_signed_in
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_signed_in_as
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signing_in
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_account_desc
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_account_label
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_deals_desc
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_deals_label
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_giveaways_desc
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_giveaways_label
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_home_desc
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tab_home_label
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_tabs_title
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_welcome_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_welcome_title
import androidx.compose.material.icons.filled.SportsEsports
import pm.bam.gamedeals.common.ui.devices.LocalDeviceFeature
import pm.bam.gamedeals.common.ui.devices.LocalDeviceRatings
import pm.bam.gamedeals.common.ui.devices.MyDevicesPicker
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_devices_body
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_devices_body_computers
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_devices_none
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_devices_title
import pm.bam.gamedeals.feature.onboarding.ui.OnboardingViewModel.OnboardingState

/** The carousel's pages, in order. [Devices] is only there while the Steam Deck and Linux feature is on. */
internal enum class OnboardingPage { Welcome, Tabs, Discover, Save, Region, Devices, Notifications, SignIn }

/** The pages to show; [withDevices] adds "Where do you play?" after the region step. */
internal fun onboardingPages(withDevices: Boolean): List<OnboardingPage> =
    OnboardingPage.entries.filter { it != OnboardingPage.Devices || withDevices }

/**
 * First-run welcome carousel (one-time, replayable from the Account hub). Explains the app and walks the
 * three interactive setup steps — region, notifications, sign-in. [onFinish] is invoked once the flow is
 * done (Skip, "Maybe later", or after the OAuth round-trip resolves); the completed flag is persisted by
 * the [OnboardingViewModel] before [onFinish] runs.
 */
@Composable
internal fun OnboardingScreen(
    onFinish: () -> Unit,
    viewModel: OnboardingViewModel = koinViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val permissionRequester = rememberNotificationPermissionRequester()
    val permissionGranted = rememberNotificationPermissionGranted()
    val platformActions = LocalPlatformActions.current

    // Per-run consent decision. It gates the consent step (the only way forward is to choose), and
    // resets on a fresh entry to the screen so a replay from the Account hub re-forces the choice. The
    // persisted opt-in can't gate this: it defaults false and can't tell "declined" from "never asked".
    var notificationsDecided by rememberSaveable { mutableStateOf(false) }
    var notificationsDeclined by rememberSaveable { mutableStateOf(false) }
    var notificationsBlocked by rememberSaveable { mutableStateOf(false) }

    // If the user tapped Allow, was refused, then granted the permission from system settings and returned,
    // honour that earlier intent: persist the opt-in and arm the poll (the display already reflects the
    // live permission via [permissionGranted]).
    LaunchedEffect(permissionGranted) {
        if (permissionGranted && notificationsBlocked) {
            notificationsBlocked = false
            viewModel.onNotificationsEnabled()
        }
    }

    OnboardingContent(
        state = state,
        countries = viewModel.countries,
        onCountrySelected = viewModel::onCountrySelected,
        notificationsPermissionGranted = permissionGranted,
        notificationsDecided = notificationsDecided,
        notificationsDeclined = notificationsDeclined,
        onAllowNotifications = {
            permissionRequester.request { granted ->
                notificationsDecided = true
                notificationsDeclined = false
                notificationsBlocked = !granted
                if (granted) viewModel.onNotificationsEnabled()
            }
        },
        onDeclineNotifications = {
            notificationsDecided = true
            notificationsDeclined = true
            notificationsBlocked = false
            viewModel.onNotificationsDeclined()
        },
        onOpenNotificationSettings = { platformActions.openAppNotificationSettings() },
        onSignIn = { viewModel.signInThenFinish(onFinish) },
        onFinish = { viewModel.finish(onFinish) },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OnboardingContent(
    state: OnboardingState,
    countries: ImmutableList<Country>,
    onCountrySelected: (Country) -> Unit,
    notificationsPermissionGranted: Boolean,
    notificationsDecided: Boolean,
    notificationsDeclined: Boolean,
    onAllowNotifications: () -> Unit,
    onDeclineNotifications: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
    onSignIn: () -> Unit,
    onFinish: () -> Unit,
) {
    // "Where do you play?" shows only while the Steam Deck and Linux switch is on. It is decided as the user leaves the
    // first page (the switch file usually loads during it) and then kept, so the step can't appear or vanish later.
    val devicesFeatureOn = LocalDeviceFeature.current.enabled
    var withDevices by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val pages = remember(withDevices ?: devicesFeatureOn) { onboardingPages(withDevices ?: devicesFeatureOn) }
    val notificationsPage = pages.indexOf(OnboardingPage.Notifications)
    val pagerState = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState.currentPage) {
        if (pagerState.currentPage > 0 && withDevices == null) withDevices = devicesFeatureOn
    }

    // A consent step blocks *all* forward progress until decided — the Next button and the swipe gesture
    // alike. Gate on settledPage so the swipe lock only engages once the pager has fully landed on the
    // step (never mid-drag, which can strand it between pages). Back always works (it scrolls
    // programmatically), so the user is gated forward, never trapped.
    val consentGateOpen = when (pagerState.settledPage) {
        notificationsPage -> notificationsDecided
        else -> true
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        // Edge-to-edge is on app-wide (MainActivity.enableEdgeToEdge) and onboarding owns no Scaffold, so
        // inset the content ourselves: safeDrawing keeps the pager (icon/heading) clear of the status bar
        // and the BottomControls clear of the gesture/nav bar. The Surface still paints under the bars.
        Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            // No Skip: the consent step is mandatory, so the only way forward is to make a choice. The
            // sign-in step keeps its own "Maybe later", so the flow still ends without an ITAD account.
            HorizontalPager(
                state = pagerState,
                userScrollEnabled = consentGateOpen,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) { page ->
                when (pages[page]) {
                    OnboardingPage.Welcome -> WelcomeSlide()
                    OnboardingPage.Tabs -> TabsSlide()
                    OnboardingPage.Discover -> DiscoverSlide()
                    OnboardingPage.Save -> SaveSlide()
                    OnboardingPage.Region -> RegionSlide(
                        selected = state.selectedCountry,
                        countries = countries,
                        onCountrySelected = onCountrySelected,
                    )
                    OnboardingPage.Devices -> DevicesSlide(
                        onNoneOfThese = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) } },
                    )
                    OnboardingPage.Notifications -> NotificationsSlide(
                        decided = notificationsDecided,
                        declined = notificationsDeclined,
                        permissionGranted = notificationsPermissionGranted,
                        onAllow = onAllowNotifications,
                        onDecline = onDeclineNotifications,
                        onOpenSettings = onOpenNotificationSettings,
                    )
                    OnboardingPage.SignIn -> SignInSlide(
                        loggedIn = state.loggedIn,
                        username = state.username,
                        signingIn = state.signingIn,
                        onSignIn = onSignIn,
                        onLater = onFinish,
                    )
                }
            }

            BottomControls(
                currentPage = pagerState.currentPage,
                pageCount = pages.size,
                canAdvance = consentGateOpen,
                onBack = { scope.launch { pagerState.animateScrollToPage(pagerState.currentPage - 1) } },
                onNext = {
                    // From where the pager is heading, and never past an undecided notifications step: a second tap
                    // before the first scroll lands would otherwise skip it while the gate still reads the old page.
                    val next = (pagerState.targetPage + 1)
                        .let { if (notificationsDecided) it else it.coerceAtMost(notificationsPage) }
                    scope.launch { pagerState.animateScrollToPage(next) }
                },
            )
        }
    }
}

@Composable
internal fun BottomControls(
    currentPage: Int,
    pageCount: Int,
    canAdvance: Boolean,
    onBack: () -> Unit,
    onNext: () -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.medium),
    ) {
    // Large text: when Back, the dots and Next don't fit, the dots give way to a short "3 / 7" (same spoken step).
    val buttonRoom = maxOf(
        rememberTextWidth(stringResource(Res.string.onboarding_back), MaterialTheme.typography.labelLarge),
        rememberTextWidth(stringResource(Res.string.onboarding_next), MaterialTheme.typography.labelLarge),
    ) + ONBOARDING_BUTTON_PADDING
    val dotsFit = maxWidth - buttonRoom * 2 >= DOTS_WIDTH
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        // Back / Next keep a fixed footprint so the dots stay centred when a control is hidden.
        Box(modifier = Modifier.widthIn(min = 72.dp)) {
            if (currentPage > 0) {
                TextButton(onClick = onBack) { Text(stringResource(Res.string.onboarding_back), maxLines = 1, softWrap = false) }
            }
        }

        if (dotsFit) {
            PageIndicator(pageCount = pageCount, currentPage = currentPage)
        } else {
            val label = stringResource(Res.string.onboarding_page_indicator, currentPage + 1, pageCount)
            Text(
                text = "${currentPage + 1} / $pageCount",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.clearAndSetSemantics { contentDescription = label },
            )
        }

        Box(modifier = Modifier.widthIn(min = 72.dp), contentAlignment = Alignment.CenterEnd) {
            // Next is dropped on the sign-in page (it owns its actions) and hidden on the consent step
            // until a choice is made (Back still works, so the user is never stuck — only gated forward).
            if (currentPage < pageCount - 1 && canAdvance) {
                TextButton(onClick = onNext) { Text(stringResource(Res.string.onboarding_next), maxLines = 1, softWrap = false) }
            }
        }
    }
    }
}

/** A text button's horizontal padding around its label (Material's text button). */
private val ONBOARDING_BUTTON_PADDING = 24.dp

/** Seven dots and their gaps, plus a little room either side. */
private val DOTS_WIDTH = 100.dp

@Composable
internal fun PageIndicator(pageCount: Int, currentPage: Int) {
    val label = stringResource(Res.string.onboarding_page_indicator, currentPage + 1, pageCount)
    Row(
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = label },
    ) {
        repeat(pageCount) { index ->
            val selected = index == currentPage
            Box(
                modifier = Modifier
                    .size(if (selected) 10.dp else 8.dp)
                    .background(
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        shape = CircleShape,
                    ),
            )
        }
    }
}

/** Shared layout for a slide: a large decorative icon, a heading, a body, then any [content]. */
@Composable
private fun SlideScaffold(
    icon: ImageVector,
    title: StringResource,
    body: StringResource,
    content: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp),
        )
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        Text(
            text = stringResource(title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.medium))
        Text(
            text = stringResource(body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        content()
    }
}

@Composable
private fun WelcomeSlide() = SlideScaffold(
    icon = Icons.Filled.LocalOffer,
    title = Res.string.onboarding_welcome_title,
    body = Res.string.onboarding_welcome_body,
)

@Composable
private fun TabsSlide() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = stringResource(Res.string.onboarding_tabs_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        TabRow(Icons.Filled.Home, Res.string.onboarding_tab_home_label, Res.string.onboarding_tab_home_desc)
        TabRow(Icons.Filled.LocalOffer, Res.string.onboarding_tab_deals_label, Res.string.onboarding_tab_deals_desc)
        TabRow(Icons.Filled.CardGiftcard, Res.string.onboarding_tab_giveaways_label, Res.string.onboarding_tab_giveaways_desc)
        TabRow(Icons.Filled.AccountCircle, Res.string.onboarding_tab_account_label, Res.string.onboarding_tab_account_desc)
    }
}

@Composable
private fun TabRow(icon: ImageVector, label: StringResource, desc: StringResource) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = GameDealsCustomTheme.spacing.medium)
            // Read the label + description as one focus stop ("Home, Your hub: …") rather than two.
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.large),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Column {
            Text(text = stringResource(label), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(desc),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DiscoverSlide() = SlideScaffold(
    icon = Icons.Filled.FilterList,
    title = Res.string.onboarding_discover_title,
    body = Res.string.onboarding_discover_body,
)

@Composable
private fun SaveSlide() = SlideScaffold(
    icon = Icons.Filled.Bookmark,
    title = Res.string.onboarding_save_title,
    body = Res.string.onboarding_save_body,
)

@Composable
private fun RegionSlide(
    selected: Country?,
    countries: ImmutableList<Country>,
    onCountrySelected: (Country) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    SlideScaffold(
        icon = Icons.Filled.Public,
        title = Res.string.onboarding_region_title,
        body = Res.string.onboarding_region_body,
    ) {
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        if (selected != null) {
            Text(
                text = "${regionFlag(selected)}  ${selected.name} (${selected.priceNote})",
                style = MaterialTheme.typography.titleMedium,
                // The leading flag emoji would otherwise be read as a second country name.
                modifier = Modifier.clearAndSetSemantics { contentDescription = "${selected.name} (${selected.priceNote})" },
            )
            Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.medium))
        }
        OutlinedButton(onClick = { showPicker = true }) {
            Text(stringResource(Res.string.onboarding_region_change))
        }
    }

    if (showPicker) {
        OnboardingRegionPicker(
            countries = countries,
            selectedId = selected?.id,
            onSelect = {
                onCountrySelected(it)
                showPicker = false
            },
            onDismiss = { showPicker = false },
        )
    }
}

@Composable
internal fun NotificationsSlide(
    decided: Boolean,
    declined: Boolean,
    permissionGranted: Boolean,
    onAllow: () -> Unit,
    onDecline: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    SlideScaffold(
        icon = Icons.Filled.Notifications,
        title = Res.string.onboarding_notifications_title,
        body = Res.string.onboarding_notifications_body,
    ) {
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        when (notificationStep(decided = decided, declined = declined, permissionGranted = permissionGranted)) {
            NotificationStep.Choose -> ConsentChoice(
                allowText = Res.string.onboarding_notifications_enable,
                declineText = Res.string.onboarding_notifications_decline,
                onAllow = onAllow,
                onDecline = onDecline,
            )

            NotificationStep.Active -> ConsentConfirmation(Res.string.onboarding_notifications_enabled)

            NotificationStep.Declined -> NotificationStateMessage(
                text = Res.string.onboarding_notifications_off,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            NotificationStep.Blocked -> {
                NotificationStateMessage(
                    text = Res.string.onboarding_notifications_denied,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.medium))
                // The in-app prompt won't reappear once refused, so send the user straight to OS settings.
                Button(onClick = onOpenSettings) {
                    Text(stringResource(Res.string.onboarding_open_settings))
                }
            }
        }
    }
}

/**
 * The forced Allow / Not now choice on the notification step. Allow is the
 * emphasized (filled) action; "Not now" is a quieter text button — both are one tap and equally reachable.
 */
@Composable
private fun ConsentChoice(
    allowText: StringResource,
    declineText: StringResource,
    onAllow: () -> Unit,
    onDecline: () -> Unit,
) {
    Button(onClick = onAllow) {
        Text(stringResource(allowText))
    }
    Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.small))
    TextButton(onClick = onDecline) {
        Text(stringResource(declineText))
    }
}

/** A confirmed-on status line (check + label), announced politely so the change reaches TalkBack. */
@Composable
private fun ConsentConfirmation(text: StringResource) {
    Row(
        // Announce the success the moment the choice flips to the confirmation, since focus was on the
        // now-gone button.
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
    ) {
        Icon(
            imageVector = Icons.Filled.Check,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

/** The notification step's status line, announced politely so a state change reaches TalkBack. */
@Composable
private fun NotificationStateMessage(text: StringResource, color: Color) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        color = color,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
    )
}

@Composable
internal fun SignInSlide(
    loggedIn: Boolean,
    username: String,
    signingIn: Boolean,
    onSignIn: () -> Unit,
    onLater: () -> Unit,
) {
    SlideScaffold(
        icon = Icons.Filled.AccountCircle,
        title = if (loggedIn) Res.string.onboarding_signin_done_title else Res.string.onboarding_signin_title,
        body = if (loggedIn) Res.string.onboarding_signin_done_body else Res.string.onboarding_signin_body,
    ) {
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        if (loggedIn) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
                Text(
                    // Same blank-name fallback as the Account hub: a login can outlive a failed
                    // profile fetch, and "Signed in as " with nothing after it reads as a bug.
                    text = if (username.isBlank()) stringResource(Res.string.onboarding_signin_signed_in)
                    else stringResource(Res.string.onboarding_signin_signed_in_as, username),
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
            Button(onClick = onLater) {
                Text(stringResource(Res.string.onboarding_done))
            }
        } else {
            // While signing in the button shows only a spinner, so give it an explicit name and announce
            // the transition — otherwise TalkBack lands on an unlabelled, disabled control.
            val signingInLabel = stringResource(Res.string.onboarding_signing_in)
            Button(
                onClick = onSignIn,
                enabled = !signingIn,
                modifier = if (signingIn) {
                    Modifier.semantics {
                        contentDescription = signingInLabel
                        liveRegion = LiveRegionMode.Polite
                    }
                } else {
                    Modifier
                },
            ) {
                if (signingIn) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    BreakableText(stringResource(Res.string.onboarding_signin_action), textAlign = TextAlign.Center)
                }
            }
            Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.small))
            TextButton(onClick = onLater, enabled = !signingIn) {
                Text(stringResource(Res.string.onboarding_signin_later))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OnboardingRegionPicker(
    countries: ImmutableList<Country>,
    selectedId: String?,
    onSelect: (Country) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) { KeepAppTextScale {
        Text(
            text = stringResource(Res.string.onboarding_region_picker_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier
                .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.small)
                .semantics { heading() },
        )
        // The regions fit on most phones, so the list rarely scrolls: keep drags on it from closing the sheet.
        LazyColumn(modifier = Modifier.fillMaxWidth().scrollWithoutDraggingSheet()) {
            items(countries, key = { it.id }) { country ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = country.id == selectedId,
                            role = Role.RadioButton,
                            onClick = { onSelect(country) },
                        )
                        .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.medium),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium),
                ) {
                    // Click + selection are owned by the row's `selectable`, so the RadioButton is a
                    // non-interactive visual; the flag emoji is decorative (the region name carries it).
                    RadioButton(selected = country.id == selectedId, onClick = null)
                    Text(
                        text = regionFlag(country),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.clearAndSetSemantics {},
                    )
                    Text(text = country.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        text = country.priceNote,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }}
}

/** A region's flag: Europe's id "EU" has a flag of its own, and "Rest of world" gets a globe. */
private fun regionFlag(country: Country): String = flagEmoji(country.id).ifEmpty { "🌐" }

/**
 * The flag emoji for a 2-letter ISO country code (two Regional Indicator Symbols, each a UTF-16 surrogate
 * pair). Returns "" for anything that isn't two A–Z letters. Mirrors the account hub's picker helper.
 */
private fun flagEmoji(countryCode: String): String {
    if (countryCode.length != 2) return ""
    val a = countryCode[0].uppercaseChar()
    val b = countryCode[1].uppercaseChar()
    if (a !in 'A'..'Z' || b !in 'A'..'Z') return ""
    return regionalIndicator(a) + regionalIndicator(b)
}

private fun regionalIndicator(letter: Char): String {
    val codePoint = 0x1F1E6 + (letter - 'A')
    val offset = codePoint - 0x10000
    val high = (0xD800 + (offset shr 10)).toChar()
    val low = (0xDC00 + (offset and 0x3FF)).toChar()
    return charArrayOf(high, low).concatToString()
}

/**
 * "Where do you play?" (Steam Deck and Linux): optional. Ticking a device saves it straight away; "None of these" saves
 * an empty choice and moves on. Leaving it untouched keeps the question open, so the game page can still ask.
 */
@Composable
private fun DevicesSlide(onNoneOfThese: () -> Unit) {
    val repository = LocalDeviceRatings.current
    val feature = LocalDeviceFeature.current
    val scope = rememberCoroutineScope()
    SlideScaffold(
        icon = Icons.Filled.SportsEsports,
        title = Res.string.onboarding_devices_title,
        body = if (feature.computers) Res.string.onboarding_devices_body_computers else Res.string.onboarding_devices_body,
    ) {
        Spacer(modifier = Modifier.size(GameDealsCustomTheme.spacing.large))
        MyDevicesPicker(
            selected = feature.myDevices,
            onChange = { devices -> scope.launch { repository.setMyDevices(devices) } },
            modifier = Modifier.widthIn(max = 360.dp),
        )
        TextButton(onClick = { scope.launch { repository.setMyDevices(emptySet()); onNoneOfThese() } }) {
            Text(stringResource(Res.string.onboarding_devices_none))
        }
    }
}

