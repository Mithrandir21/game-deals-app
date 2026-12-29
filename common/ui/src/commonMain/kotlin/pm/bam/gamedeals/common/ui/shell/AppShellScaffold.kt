package pm.bam.gamedeals.common.ui.shell

import pm.bam.gamedeals.common.ui.layout.KeepAppTextScale
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import pm.bam.gamedeals.common.ui.layout.rememberWidestTextWidth
import pm.bam.gamedeals.common.ui.layout.shrunkTo
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import pm.bam.gamedeals.common.ui.generated.resources.Res
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_more_action
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_notifications_action
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_notifications_unread
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_overflow_stores
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_search_action
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_search_close
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_search_placeholder
import pm.bam.gamedeals.common.ui.generated.resources.app_shell_title
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * The Material3 [Scaffold] shell hosting the bottom [NavigationBar] and shared [TopAppBar].
 * Manages tab selection, search field expansion, and hide-on-scroll behavior.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameDealsAppShell(
    selectedTab: TopLevelDestination?,
    showTopBar: Boolean,
    showBottomBar: Boolean,
    onSelectTab: (TopLevelDestination) -> Unit,
    activeSearchQuery: String?,
    onSearchSubmit: (String) -> Unit,
    onSearchClosed: () -> Unit,
    onBrowseStores: (() -> Unit)? = null,
    showNotifications: Boolean = false,
    notificationUnreadCount: Int = 0,
    onOpenNotifications: () -> Unit = {},
    modifier: Modifier = Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    var overflowExpanded by remember { mutableStateOf(false) }

    // Show search field if manually opened or if there's an active query on the Deals tab.
    var manualSearch by rememberSaveable { mutableStateOf(false) }
    var searchText by rememberSaveable { mutableStateOf("") }
    val isDealsTab = selectedTab == TopLevelDestination.DEALS
    val showSearchField = manualSearch || (isDealsTab && activeSearchQuery != null)

    // Sync the field text with the active query when the field opens or the query changes. What it last synced to is
    // saved too, so a recreated screen (rotation, process restore) keeps the unsubmitted text instead of resetting it.
    var syncedShow by rememberSaveable { mutableStateOf(false) }
    var syncedQuery by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(showSearchField, activeSearchQuery) {
        if (showSearchField == syncedShow && activeSearchQuery == syncedQuery) return@LaunchedEffect
        syncedShow = showSearchField
        syncedQuery = activeSearchQuery
        if (showSearchField) searchText = activeSearchQuery.orEmpty()
    }
    // Close a manually opened search on a real tab change, not when the screen is recreated.
    var searchTab by rememberSaveable { mutableStateOf(selectedTab?.name) }
    LaunchedEffect(selectedTab) {
        if (selectedTab?.name == searchTab) return@LaunchedEffect
        searchTab = selectedTab?.name
        manualSearch = false
    }

    // Both bars hide on scroll-down, re-enter on scroll-up: the top bar uses Material's enterAlways
    // behavior; the bottom bar mirrors its collapse progress (below) so they move + settle in lockstep.
    val topScrollBehavior = TopAppBarDefaults.enterAlwaysScrollBehavior(rememberTopAppBarState())
    // Measured at layout time rather than hardcoded: the bar's real height is 80.dp PLUS the bottom
    // safe-area inset (the iOS home-indicator band). A fixed 80.dp left that band stuck on screen
    // when the bar slid down to hide.
    var bottomBarHeightPx by remember { mutableStateOf(0f) }

    // Snap both bars back to fully shown on tab change / return to a tab route.
    LaunchedEffect(selectedTab, showTopBar, showBottomBar) {
        topScrollBehavior.state.heightOffset = 0f
    }

    Scaffold(
        // Feed the tab content's nested scroll to the bars while shown.
        modifier = modifier.then(
            if (showTopBar || showBottomBar) Modifier.nestedScroll(topScrollBehavior.nestedScrollConnection) else Modifier,
        ),
        // Inner screens own their insets; the bars below consume their own via M3 defaults.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            if (showTopBar) {
                TopAppBar(
                    scrollBehavior = topScrollBehavior,
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    title = {
                        if (showSearchField) {
                            ToolbarSearchField(
                                value = searchText,
                                onValueChange = { searchText = it },
                                onSubmit = {
                                    if (searchText.isNotBlank()) {
                                        onSearchSubmit(searchText)
                                        manualSearch = false
                                    }
                                },
                                onClose = {
                                    manualSearch = false
                                    searchText = ""
                                    onSearchClosed()
                                },
                            )
                        } else {
                            Text(
                                modifier = Modifier.semantics { heading() },
                                text = stringResource(Res.string.app_shell_title),
                            )
                        }
                    },
                    actions = {
                        if (!showSearchField) {
                            if (showNotifications) {
                                // The badge carries the tally; the merged description carries it for TalkBack,
                                // so the bare number isn't announced on its own.
                                val notificationsCd = if (notificationUnreadCount > 0) {
                                    stringResource(Res.string.app_shell_notifications_unread, notificationUnreadCount)
                                } else {
                                    stringResource(Res.string.app_shell_notifications_action)
                                }
                                IconButton(onClick = onOpenNotifications) {
                                    if (notificationUnreadCount > 0) {
                                        BadgedBox(
                                            badge = { Badge { Text(notificationUnreadCount.toString()) } },
                                            modifier = Modifier.semantics { contentDescription = notificationsCd },
                                        ) {
                                            Icon(Icons.Filled.Notifications, contentDescription = null)
                                        }
                                    } else {
                                        Icon(Icons.Filled.Notifications, contentDescription = notificationsCd)
                                    }
                                }
                            }
                            IconButton(onClick = {
                                searchText = activeSearchQuery.orEmpty()
                                manualSearch = true
                            }) {
                                Icon(Icons.Filled.Search, contentDescription = stringResource(Res.string.app_shell_search_action))
                            }
                            if (onBrowseStores != null) {
                                IconButton(onClick = { overflowExpanded = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.app_shell_more_action))
                                }
                                DropdownMenu(
                                    expanded = overflowExpanded,
                                    onDismissRequest = { overflowExpanded = false },
                                ) { KeepAppTextScale {
                                    DropdownMenuItem(
                                        text = { Text(stringResource(Res.string.app_shell_overflow_stores)) },
                                        onClick = {
                                            overflowExpanded = false
                                            onBrowseStores()
                                        },
                                    )
                                }}
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (showBottomBar) BoxWithConstraints {
                // Large text: labels shrink a little to fit their share of the bar. When even that isn't enough, only
                // the current tab shows its label (a standard Material pattern), shrunk to fit but never below 70% of
                // normal size; screen readers still read every tab's name. Measured here rather than left to automatic
                // sizing, which let labels end in "…" ("Giveaw…") on iPhone.
                val tabs = TopLevelDestination.entries
                val labelStyle = MaterialTheme.typography.labelMedium
                val labels = tabs.map { stringResource(it.label) }
                val widestLabel = rememberWidestTextWidth(labels, labelStyle)
                val selectedLabel = rememberTextWidth(selectedTab?.let { stringResource(it.label) } ?: "", labelStyle)
                val labelRoom = (maxWidth - NAV_ITEM_SPACING * (tabs.size - 1)) / tabs.size - NAV_LABEL_PADDING
                val showAllLabels = widestLabel * NAV_LABEL_MIN_SHRINK <= labelRoom
                val labelScale = if (showAllLabels) {
                    minOf(1f, labelRoom / widestLabel)
                } else {
                    minOf(1f, maxOf(labelRoom / selectedLabel, NAV_LABEL_MIN_SHRINK / LocalDensity.current.fontScale))
                }
                NavigationBar(
                    // Mirror the top bar's collapse: 0 = fully shown, +height = slid off the bottom.
                    modifier = Modifier
                        .onSizeChanged { bottomBarHeightPx = it.height.toFloat() }
                        .graphicsLayer {
                            translationY = bottomBarHeightPx * topScrollBehavior.state.collapsedFraction
                        }
                ) {
                    tabs.forEach { tab ->
                        NavigationBarItem(
                            alwaysShowLabel = showAllLabels,
                            selected = selectedTab == tab,
                            onClick = { onSelectTab(tab) },
                            // The unread tally lives on the toolbar's notification bell, not here — one
                            // on-screen surface for the signal rather than two showing the same number.
                            // With its label hidden (large text, not the current tab) the icon carries the tab's name.
                            icon = {
                                Icon(tab.icon, contentDescription = if (!showAllLabels && selectedTab != tab) stringResource(tab.label) else null)
                            },
                            // One line, at the size worked out above: a label too long for its item broke mid-word
                            // onto a second line ("Giveaways", "Account") or ended in "…".
                            label = {
                                Text(
                                    text = stringResource(tab.label),
                                    style = labelStyle.shrunkTo(labelScale, LocalDensity.current),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { padding ->
        // Content spacing on tab routes; detail routes own their own padding.
        // Ignore bottom padding to avoid the gap when the bottom bar hides.
        val layoutDirection = LocalLayoutDirection.current
        val contentPadding = if (showTopBar) {
            PaddingValues(
                start = padding.calculateStartPadding(layoutDirection),
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(layoutDirection),
                bottom = 0.dp,
            )
        } else {
            padding
        }
        val navigationBars = WindowInsets.navigationBars
        val density = LocalDensity.current
        val bottomCover: () -> Int = {
            val bar = if (showBottomBar) (bottomBarHeightPx * (1f - topScrollBehavior.state.collapsedFraction)).roundToInt() else 0
            max(bar, navigationBars.getBottom(density))
        }
        // The bar's full height (it already includes the system navigation bar), for lists to leave at their end.
        val navigationBarBottom = navigationBars.getBottom(density)
        val bottomClearance = with(density) {
            (if (showBottomBar) max(bottomBarHeightPx.roundToInt(), navigationBarBottom) else navigationBarBottom).toDp()
        }
        CompositionLocalProvider(LocalShellBottomCover provides bottomCover, LocalShellBottomClearance provides bottomClearance) {
            content(contentPadding)
        }
    }
}

/**
 * Inline toolbar search field. Submitting navigates to Deals; closing clears the search.
 */
@Composable
private fun ToolbarSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    // Focus + raise the keyboard as soon as the field is revealed.
    LaunchedEffect(Unit) { focusRequester.requestFocus() }

    TextField(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focusRequester),
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        placeholder = { Text(stringResource(Res.string.app_shell_search_placeholder)) },
        trailingIcon = {
            IconButton(onClick = onClose) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.app_shell_search_close))
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = {
            keyboardController?.hide()
            onSubmit()
        }),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
            disabledContainerColor = Color.Transparent,
            focusedIndicatorColor = Color.Transparent,
            unfocusedIndicatorColor = Color.Transparent,
            cursorColor = MaterialTheme.colorScheme.onPrimaryContainer,
            focusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
            unfocusedTextColor = MaterialTheme.colorScheme.onPrimaryContainer,
        ),
    )
}

@Preview
@Composable
private fun GameDealsAppShell_Preview() {
    GameDealsTheme {
        GameDealsAppShell(
            selectedTab = TopLevelDestination.HOME,
            showTopBar = true,
            showBottomBar = true,
            onSelectTab = {},
            activeSearchQuery = null,
            onSearchSubmit = {},
            onSearchClosed = {},
            showNotifications = true,
            notificationUnreadCount = 3,
            content = { padding ->
                Text("Content", modifier = Modifier.padding(padding))
            }
        )
    }
}

/**
 * How many pixels at the bottom of a tab screen the shell currently covers: the visible part of the bottom
 * bar, or the system navigation bar once the bar has slid away. Read at placement time, so following the
 * bar as it slides costs no recomposition.
 */
private val LocalShellBottomCover = staticCompositionLocalOf<() -> Int> { { 0 } }

private val LocalShellBottomClearance = compositionLocalOf<Dp?> { null }

/**
 * Space a tab screen's scrolling content leaves at its end. Tab content runs underneath the shell's bottom bar so the
 * bar can slide away on scroll, but a list too short to scroll never moves it, so without this its last items stayed
 * under the bar. It is the bar's full height while the shell shows one (a gap that only appears at the end of a list
 * once the bar has slid away), else the system navigation bar.
 */
@Composable
fun shellBottomClearance(): Dp = LocalShellBottomClearance.current
    ?: WindowInsets.navigationBars.only(WindowInsetsSides.Bottom).asPaddingValues().calculateBottomPadding()

/**
 * A tab screen's snackbar host. Tab content runs underneath the shell's bottom bar (so the bar can slide
 * away on scroll), which left a plain host's messages hidden behind the bar; this one sits just above it.
 */
@Composable
fun TabSnackbarHost(hostState: SnackbarHostState, modifier: Modifier = Modifier) {
    val cover = LocalShellBottomCover.current
    SnackbarHost(hostState = hostState, modifier = modifier.offset { IntOffset(0, -cover()) })
}

/** The bar's labels shrink to this share of their size before only the current tab keeps its label. */
private const val NAV_LABEL_MIN_SHRINK = 0.7f
/** Material's gap between bottom-bar items. */
private val NAV_ITEM_SPACING = 8.dp
/** A margin each side of a bottom-bar label, so it never touches the next item. */
private val NAV_LABEL_PADDING = 4.dp
