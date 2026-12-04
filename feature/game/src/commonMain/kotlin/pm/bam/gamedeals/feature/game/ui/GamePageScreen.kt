@file:Suppress("DEPRECATION")

package pm.bam.gamedeals.feature.game.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import pm.bam.gamedeals.common.ui.layout.rememberTextWidth
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.gestures.rememberScrollableState
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.LibraryAddCheck
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.ui.tooling.preview.Preview
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import kotlin.math.roundToInt
import kotlinx.coroutines.launch
import pm.bam.gamedeals.common.ui.SingleEventEffect
import pm.bam.gamedeals.common.ui.adaptive.readableSideMargin
import pm.bam.gamedeals.common.ui.components.DiscountBadge
import pm.bam.gamedeals.common.ui.components.PriceBlock
import pm.bam.gamedeals.common.ui.components.StoreIcon
import pm.bam.gamedeals.common.ui.share.DealShareSheet
import pm.bam.gamedeals.common.ui.share.rememberDealSharer
import pm.bam.gamedeals.common.ui.theme.GameDealsCustomTheme
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.DealQuality
import pm.bam.gamedeals.domain.models.GameDetails
import pm.bam.gamedeals.domain.models.IgdbImageSize
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.domain.models.igdbImageUrl
import pm.bam.gamedeals.domain.models.portrait
import pm.bam.gamedeals.domain.repositories.notes.NoteState
import pm.bam.gamedeals.feature.game.generated.resources.Res
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_back_button
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_message
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_search_button
import pm.bam.gamedeals.feature.game.generated.resources.game_details_no_match_title
import pm.bam.gamedeals.feature.game.generated.resources.game_not_found_message
import pm.bam.gamedeals.feature.game.generated.resources.game_not_found_toolbar_title
import pm.bam.gamedeals.feature.game.generated.resources.game_details_released_label
import pm.bam.gamedeals.feature.game.generated.resources.game_page_deal_quality_all_time_low_title
import pm.bam.gamedeals.feature.game.generated.resources.game_page_deal_quality_elevated_title
import pm.bam.gamedeals.feature.game.generated.resources.game_page_deal_quality_near_low_title
import pm.bam.gamedeals.feature.game.generated.resources.game_details_title_match_warning_cd
import pm.bam.gamedeals.feature.game.generated.resources.game_page_buy_box_cd
import pm.bam.gamedeals.feature.game.generated.resources.game_page_buy_box_open
import pm.bam.gamedeals.feature.game.generated.resources.game_page_buy_box_store
import pm.bam.gamedeals.feature.game.generated.resources.game_page_tab_about
import pm.bam.gamedeals.feature.game.generated.resources.game_page_tab_community
import pm.bam.gamedeals.feature.game.generated.resources.game_page_tab_deal
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_actions_need_itad
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_data_loading_error_msg
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_data_loading_error_retry
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_game_image
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_loading_indicator
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_navigation_back_button
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_note_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_note_edit_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_note_load_failed
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_store_deal_row_description
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_collection_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_collection_remove_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_favourite_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_favourite_remove_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_ignore_add_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_ignore_remove_action
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_more_actions
import pm.bam.gamedeals.feature.game.generated.resources.game_screen_toolbar_title_loading
import pm.bam.gamedeals.feature.game.ui.GamePageViewModel.GamePageData
import pm.bam.gamedeals.logging.analytics.Analytics
import pm.bam.gamedeals.logging.analytics.AnalyticsEvents
import pm.bam.gamedeals.common.ui.generated.resources.Res as CommonRes
import pm.bam.gamedeals.common.ui.generated.resources.library_action_failed
import pm.bam.gamedeals.common.navigation.SignInPromptController
import pm.bam.gamedeals.common.ui.generated.resources.videogame_thumb
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

/** Which facet a tab's "Retry" re-fetches — threaded down to the tabs and dispatched to the VM at the top. */
internal enum class RetrySection { Deals, PriceHistory, GameMeta, Igdb }

/** Height of the condensed price bar that fades in as the hero collapses. */
private val STICKY_BAR_HEIGHT = 56.dp
private val HERO_COVER_WIDTH = 96.dp

/** A top-bar icon button's width; the bar holds back plus up to four of them. */
private val TOP_BAR_ICON = 48.dp

/** The top bar goes compact when its title would have less than this share of [TITLE_SAMPLE]'s width. */
private const val TOP_BAR_TITLE_AT = 0.5f

/** A tab's horizontal padding around its label (Material's tab). */
private val TAB_LABEL_PADDING = 32.dp

/** A typical game title; the hero stacks when the title has less than [STACK_AT] of its width beside the cover. */
private const val TITLE_SAMPLE = "Red Dead Redemption"
private const val STACK_AT = 0.8f
private const val BUY_BOX_STORE_SAMPLE = "at GreenManGaming"
private const val DISCOUNT_SAMPLE = "-80%"
private const val PRICE_SAMPLE = "$59.99"

/**
 * The unified Game Page (epic #291), redesigned into three intent-based tabs — **Deal**, **About** and
 * **Community** — under a collapsing hero whose "buy box" (best price + discount + store + all-time-low) is
 * the single source of price truth. As the hero scrolls away a condensed price bar fades in so the best
 * deal stays one tap away from any tab. Reuses the standalone [PriceHistoryChart] and [ScreenshotViewerDialog]
 * plus shared [PriceBlock]/[DiscountBadge] components. The three tab bodies live in the sibling
 * GamePage{Deal,About,Community}Tab files, with shared section helpers in GamePageCommon.
 */
@Composable
internal fun GamePageScreen(
    onBack: () -> Unit,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onSimilarGameClick: (igdbGameId: Long) -> Unit = {},
    onSearchDealsByTitle: (title: String) -> Unit = {},
    onBundleClick: (bundleId: Int) -> Unit = {},
    // Lets an embedding host (e.g. the Deals tablet detail pane) control the back arrow independently of
    // the personal actions (waitlist/collection/note), which always stay.
    showBackButton: Boolean = true,
    viewModel: GamePageViewModel = koinViewModel(),
) {
    val data = viewModel.uiState.collectAsStateWithLifecycle()
    val isFavourite = viewModel.isWaitlisted.collectAsStateWithLifecycle()
    val isCollected = viewModel.isCollected.collectAsStateWithLifecycle()
    val isIgnored = viewModel.isIgnored.collectAsStateWithLifecycle()
    val noteState = viewModel.noteState.collectAsStateWithLifecycle()
    val followedFranchiseIds = viewModel.followedFranchiseIds.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionFailed = stringResource(CommonRes.string.library_action_failed)

    val dealSharer = rememberDealSharer()
    DealShareSheet(dealSharer)
    SingleEventEffect(viewModel.events) { event ->
        when (event) {
            is GamePageViewModel.GameUiEvent.ShareDeal -> dealSharer.share(event.share)
            GamePageViewModel.GameUiEvent.SignInRequired -> SignInPromptController.request()
            GamePageViewModel.GameUiEvent.ActionFailed -> snackbarHostState.showSnackbar(actionFailed)
        }
    }

    GamePageContent(
        showBackButton = showBackButton,
        data = data.value,
        isFavourite = isFavourite.value,
        isCollected = isCollected.value,
        isIgnored = isIgnored.value,
        noteState = noteState.value,
        followedFranchiseIds = followedFranchiseIds.value,
        onBack = onBack,
        goToWeb = goToWeb,
        onSimilarGameClick = onSimilarGameClick,
        onSearchDealsByTitle = onSearchDealsByTitle,
        onShareDeal = { info, store, deal -> viewModel.onShareDealClicked(info, store, deal) },
        onToggleFollowFranchise = viewModel::toggleFollowFranchise,
        onToggleFavourite = viewModel::toggleWaitlist,
        onToggleCollection = viewModel::toggleCollection,
        onToggleIgnore = viewModel::toggleIgnore,
        onSaveNote = viewModel::setNote,
        onDeleteNote = viewModel::deleteNote,
        onRetryNote = viewModel::retryNote,
        onRetry = viewModel::reload,
        onWarningTap = viewModel::onWarningTap,
        onPickerDismiss = viewModel::onPickerDismiss,
        onCandidatePicked = viewModel::onCandidatePicked,
        onBundleClick = onBundleClick,
        onRegionsSelected = viewModel::onRegionsSelected,
        onRetrySection = { section ->
            when (section) {
                RetrySection.Deals -> viewModel.retryDeals()
                RetrySection.PriceHistory -> viewModel.retryPriceHistory()
                RetrySection.GameMeta -> viewModel.retryGameMeta()
                RetrySection.Igdb -> viewModel.retryIgdb()
            }
        },
        snackbarHostState = snackbarHostState,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GamePageContent(
    showBackButton: Boolean = true,
    data: GamePageData,
    isFavourite: Boolean,
    isCollected: Boolean,
    isIgnored: Boolean,
    noteState: NoteState,
    followedFranchiseIds: Set<Long>,
    onBack: () -> Unit,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onSimilarGameClick: (igdbGameId: Long) -> Unit,
    onSearchDealsByTitle: (title: String) -> Unit,
    onShareDeal: (GameDetails.GameInfo, Store, GameDetails.GameDeal) -> Unit,
    onToggleFollowFranchise: (franchiseId: Long, name: String) -> Unit,
    onToggleFavourite: () -> Unit,
    onToggleCollection: () -> Unit,
    onToggleIgnore: () -> Unit,
    onSaveNote: (String) -> Unit,
    onDeleteNote: () -> Unit,
    onRetryNote: () -> Unit = {},
    onRetry: () -> Unit,
    onWarningTap: () -> Unit,
    onPickerDismiss: () -> Unit,
    onCandidatePicked: (igdbGameId: Long) -> Unit,
    onBundleClick: (bundleId: Int) -> Unit,
    onRegionsSelected: () -> Unit,
    onRetrySection: (RetrySection) -> Unit,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val currentOnRetry by rememberUpdatedState(onRetry)
    val errorMessage = stringResource(Res.string.game_screen_data_loading_error_msg)
    val errorRetry = stringResource(Res.string.game_screen_data_loading_error_retry)

    // "My note" is a personal action, not page content — it lives in the top bar and opens this dialog.
    var editingNote by remember { mutableStateOf(false) }
    val note = (noteState as? NoteState.Known)?.text
    val scope = rememberCoroutineScope()
    val noIdentityMessage = stringResource(Res.string.game_screen_actions_need_itad)
    val noteLoadFailed = stringResource(Res.string.game_screen_note_load_failed)
    val noteRetry = stringResource(Res.string.game_screen_data_loading_error_retry)

    val title = when (data) {
        is GamePageData.Data -> data.title
        is GamePageData.NoMatch -> data.title
        GamePageData.NotFound -> stringResource(Res.string.game_not_found_toolbar_title)
        else -> stringResource(Res.string.game_screen_toolbar_title_loading)
    }

    // Large text and zoom: when the title would get too little room beside four buttons, collection and note move
    // into the overflow menu and only the waitlist button stays.
    val titleRoom = rememberTextWidth(TITLE_SAMPLE, MaterialTheme.typography.titleLarge)
    val screenWidth = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() }
    val compactBar = screenWidth - TOP_BAR_ICON * 5 - GameDealsCustomTheme.spacing.large < titleRoom * TOP_BAR_TITLE_AT

    Surface(color = MaterialTheme.colorScheme.background) {
        Scaffold(
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        titleContentColor = MaterialTheme.colorScheme.primary,
                    ),
                    title = {
                        Text(
                            modifier = Modifier.semantics { heading() },
                            text = title,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        if (showBackButton) {
                            IconButton(onClick = onBack) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = stringResource(Res.string.game_screen_navigation_back_button),
                                )
                            }
                        }
                    },
                    actions = {
                        // A game that doesn't exist has nothing to waitlist, collect or note.
                        if (data == GamePageData.NotFound) return@TopAppBar
                        val isUncertainMatch = (data as? GamePageData.Data)?.isUncertainMatch == true
                        val canAct = data is GamePageData.Data
                        // With no IsThereAnyDeal match there's nothing to waitlist, collect, ignore or note, so the
                        // actions look unavailable and a tap says why instead of doing nothing.
                        val hasIdentity = (data as? GamePageData.Data)?.gameId != null
                        val explainNoIdentity: () -> Unit = { scope.launch { snackbarHostState.showSnackbar(noIdentityMessage) } }
                        val unavailable = LocalContentColor.current.copy(alpha = UNAVAILABLE_ALPHA)
                        fun idleTint(base: Color) = if (hasIdentity) base else unavailable
                        if (isUncertainMatch) {
                            IconButton(onClick = onWarningTap) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = stringResource(Res.string.game_details_title_match_warning_cd),
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            }
                        }
                        // Waitlist (bookmark) + Collection (library-check) + Note are the primary actions; Ignore folds into
                        // the overflow menu, and with large text collection and note join it.
                        IconButton(enabled = canAct, onClick = if (hasIdentity) onToggleFavourite else explainNoIdentity) {
                            Icon(
                                imageVector = if (isFavourite) Icons.Filled.Bookmark else Icons.Outlined.BookmarkBorder,
                                tint = if (isFavourite) MaterialTheme.colorScheme.primary else idleTint(LocalContentColor.current),
                                contentDescription = stringResource(
                                    if (isFavourite) Res.string.game_screen_favourite_remove_action else Res.string.game_screen_favourite_add_action
                                ),
                            )
                        }
                        val onCollectionClick = if (hasIdentity) onToggleCollection else explainNoIdentity
                        val collectionIcon = if (isCollected) Icons.Filled.LibraryAddCheck else Icons.Outlined.LibraryAddCheck
                        val collectionTint = if (isCollected) MaterialTheme.colorScheme.primary else idleTint(LocalContentColor.current)
                        val collectionLabel = stringResource(
                            if (isCollected) Res.string.game_screen_collection_remove_action else Res.string.game_screen_collection_add_action
                        )
                        // The editor opens only on a known note: one still loading would open empty, and saving
                        // that would overwrite the note the user couldn't see.
                        val noteEnabled = canAct && noteState != NoteState.Loading
                        val onNoteClick: () -> Unit = {
                            when {
                                !hasIdentity -> explainNoIdentity()
                                noteState == NoteState.Unavailable -> scope.launch {
                                    val result = snackbarHostState.showSnackbar(noteLoadFailed, actionLabel = noteRetry)
                                    if (result == SnackbarResult.ActionPerformed) onRetryNote()
                                }
                                else -> editingNote = true
                            }
                        }
                        val noteTint = if (note != null) MaterialTheme.colorScheme.primary else idleTint(LocalContentColor.current)
                        val noteLabel = stringResource(if (note != null) Res.string.game_screen_note_edit_action else Res.string.game_screen_note_add_action)
                        if (!compactBar) {
                            IconButton(enabled = canAct, onClick = onCollectionClick) {
                                Icon(imageVector = collectionIcon, tint = collectionTint, contentDescription = collectionLabel)
                            }
                            IconButton(enabled = noteEnabled, onClick = onNoteClick) {
                                Icon(imageVector = Icons.Filled.Edit, tint = noteTint, contentDescription = noteLabel)
                            }
                        }
                        Box {
                            var menuExpanded by remember { mutableStateOf(false) }
                            IconButton(onClick = { menuExpanded = true }) {
                                Icon(
                                    imageVector = Icons.Filled.MoreVert,
                                    contentDescription = stringResource(Res.string.game_screen_more_actions),
                                )
                            }
                            DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                                if (compactBar) {
                                    DropdownMenuItem(
                                        text = { Text(collectionLabel) },
                                        leadingIcon = { Icon(imageVector = collectionIcon, tint = collectionTint, contentDescription = null) },
                                        enabled = canAct,
                                        onClick = {
                                            menuExpanded = false
                                            onCollectionClick()
                                        },
                                    )
                                    DropdownMenuItem(
                                        text = { Text(noteLabel) },
                                        leadingIcon = { Icon(imageVector = Icons.Filled.Edit, tint = noteTint, contentDescription = null) },
                                        enabled = noteEnabled,
                                        onClick = {
                                            menuExpanded = false
                                            onNoteClick()
                                        },
                                    )
                                }
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            stringResource(
                                                if (isIgnored) Res.string.game_screen_ignore_remove_action else Res.string.game_screen_ignore_add_action
                                            )
                                        )
                                    },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = Icons.Filled.VisibilityOff,
                                            tint = if (isIgnored) MaterialTheme.colorScheme.error else LocalContentColor.current,
                                            contentDescription = null,
                                        )
                                    },
                                    enabled = canAct,
                                    onClick = {
                                        menuExpanded = false
                                        if (hasIdentity) onToggleIgnore() else explainNoIdentity()
                                    },
                                )
                            }
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        ) { innerPadding ->
            val loadingCd = stringResource(Res.string.game_screen_loading_indicator)
            when (data) {
                GamePageData.Loading -> CircularProgressIndicator(
                    modifier = Modifier
                        .padding(innerPadding)
                        .fillMaxSize()
                        .wrapContentSize(Alignment.Center)
                        .semantics { contentDescription = loadingCd },
                )

                GamePageData.Error -> LaunchedEffect(snackbarHostState) {
                    val result = snackbarHostState.showSnackbar(message = errorMessage, actionLabel = errorRetry)
                    if (result == SnackbarResult.ActionPerformed) currentOnRetry()
                }

                GamePageData.NotFound -> NotFoundSection(modifier = Modifier.padding(innerPadding), onBack = onBack)

                is GamePageData.NoMatch -> NoMatchSection(
                    modifier = Modifier.padding(innerPadding),
                    title = data.title,
                    onSearch = { onSearchDealsByTitle(data.title) },
                    onBack = onBack,
                )

                is GamePageData.Data -> GamePageBody(
                    modifier = Modifier.padding(innerPadding),
                    data = data,
                    followedFranchiseIds = followedFranchiseIds,
                    goToWeb = goToWeb,
                    onSimilarGameClick = onSimilarGameClick,
                    onShareDeal = onShareDeal,
                    onToggleFollowFranchise = onToggleFollowFranchise,
                    onBundleClick = onBundleClick,
                    onRegionsSelected = onRegionsSelected,
                    onRetrySection = onRetrySection,
                )
            }
        }
    }

    if (data is GamePageData.Data && editingNote) {
        NoteEditDialog(initial = note.orEmpty(), onDismiss = { editingNote = false }, onConfirm = { text, openedWith ->
            editingNote = false
            when (val edit = noteEdit(text, openedWith)) {
                is NoteEdit.Save -> onSaveNote(edit.text)
                NoteEdit.Delete -> onDeleteNote()
                NoteEdit.Nothing -> Unit
            }
        })
    }

    if (data is GamePageData.Data && data.showPicker) {
        CandidatePickerSheet(data = data, onDismiss = onPickerDismiss, onCandidatePicked = onCandidatePicked, onRetry = onWarningTap)
    }
}

/**
 * The collapsing-hero + 3-tab body. The hero (cover, title, ratings, buy box) is rendered once in a
 * translated header overlay above a pinned [TabRow]; the three tab bodies are pages of a [HorizontalPager],
 * each its own [LazyColumn] so they scroll — and retain scroll position — independently. As the user scrolls
 * a tab, a [NestedScrollConnection] collapses the hero first (translating the header up); a condensed
 * [StickyPriceBar] crossfades in beneath the tabs so the best price is always reachable.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun GamePageBody(
    modifier: Modifier,
    data: GamePageData.Data,
    followedFranchiseIds: Set<Long>,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onSimilarGameClick: (igdbGameId: Long) -> Unit,
    onShareDeal: (GameDetails.GameInfo, Store, GameDetails.GameDeal) -> Unit,
    onToggleFollowFranchise: (franchiseId: Long, name: String) -> Unit,
    onBundleClick: (bundleId: Int) -> Unit,
    onRegionsSelected: () -> Unit,
    onRetrySection: (RetrySection) -> Unit,
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val pagerState = rememberPagerState { 3 }
    val listStates = List(3) { rememberLazyListState() }
    val tabs = listOf(
        stringResource(Res.string.game_page_tab_deal),
        stringResource(Res.string.game_page_tab_about),
        stringResource(Res.string.game_page_tab_community),
    )

    // Collapsing-hero geometry. Heights are measured from content (independent of the scroll offset, so no
    // feedback loop); only the offset drives the collapse.
    val heroPx = remember { mutableFloatStateOf(0f) }
    val tabPx = remember { mutableFloatStateOf(0f) }
    val heroOffset = remember { mutableFloatStateOf(0f) }
    // The condensed price bar grows with the text size, so a large price isn't clipped.
    val stickyHeight = maxOf(STICKY_BAR_HEIGHT, with(density) { MaterialTheme.typography.titleMedium.lineHeight.toDp() } + GameDealsCustomTheme.spacing.large * 2)
    val stickyPx = if (data.buyBox != null) with(density) { stickyHeight.toPx() } else 0f
    val collapseFraction = if (heroPx.floatValue > 0f) (-heroOffset.floatValue / heroPx.floatValue).coerceIn(0f, 1f) else 0f

    val connection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta >= 0f) return Offset.Zero // scrolling down → handled in onPostScroll (expand only at top)
                val max = heroPx.floatValue
                val newOffset = (heroOffset.floatValue + delta).coerceIn(-max, 0f)
                val consumed = newOffset - heroOffset.floatValue
                heroOffset.floatValue = newOffset
                return Offset(0f, consumed)
            }

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val delta = available.y
                if (delta <= 0f) return Offset.Zero
                val max = heroPx.floatValue
                val newOffset = (heroOffset.floatValue + delta).coerceIn(-max, 0f)
                val used = newOffset - heroOffset.floatValue
                heroOffset.floatValue = newOffset
                return Offset(0f, used)
            }
        }
    }

    // Drags that start on the header move it too: first the hero collapses (or, going back, the list returns to its
    // top), then the rest goes to the open tab's list. Without this, a header taller than the screen (very large text
    // with display zoom) would leave nothing to scroll.
    val headerScroll = rememberScrollableState { delta ->
        val list = listStates[pagerState.currentPage]
        val max = heroPx.floatValue
        if (delta > 0f) {
            val newOffset = (heroOffset.floatValue - delta).coerceIn(-max, 0f)
            val used = heroOffset.floatValue - newOffset
            heroOffset.floatValue = newOffset
            used + list.dispatchRawDelta(delta - used)
        } else {
            val listUsed = list.dispatchRawDelta(delta)
            val newOffset = (heroOffset.floatValue - (delta - listUsed)).coerceIn(-max, 0f)
            val used = heroOffset.floatValue - newOffset
            heroOffset.floatValue = newOffset
            listUsed + used
        }
    }

    // The pinned header bottom (where tab content must start): visible hero + tab row + the growing strip.
    val contentTopPx = (heroOffset.floatValue + heroPx.floatValue + tabPx.floatValue + stickyPx * collapseFraction).coerceAtLeast(0f)
    val contentTopDp = with(density) { contentTopPx.toDp() }

    BoxWithConstraints(modifier = modifier.fillMaxSize().nestedScroll(connection)) {
        // On tablets the page centres at a readable width; the tab lists stay full width so the margins scroll.
        val side = readableSideMargin(maxWidth)
        val contentWidth = maxWidth - side * 2
        HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
            LazyColumn(
                state = listStates[page],
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = side,
                    top = contentTopDp + GameDealsCustomTheme.spacing.large,
                    end = side,
                    bottom = GameDealsCustomTheme.spacing.large,
                ),
                verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.large),
            ) {
                item(key = "tab-$page") {
                    when (page) {
                        0 -> DealTab(
                            data = data,
                            goToWeb = goToWeb,
                            onShareDeal = onShareDeal,
                            onBundleClick = onBundleClick,
                            onRegionsSelected = onRegionsSelected,
                            onRetrySection = onRetrySection,
                        )
                        1 -> AboutTab(
                            data = data,
                            followedFranchiseIds = followedFranchiseIds,
                            goToWeb = goToWeb,
                            onSimilarGameClick = onSimilarGameClick,
                            onToggleFollowFranchise = onToggleFollowFranchise,
                            onRetryIgdb = { onRetrySection(RetrySection.Igdb) },
                        )
                        else -> CommunityTab(data = data, onRetry = { onRetrySection(RetrySection.GameMeta) })
                    }
                }
            }
        }

        // Header overlay: drawn over the pager, translated up by the collapse offset. Opaque so content
        // scrolling underneath the hero band stays hidden.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                // The header may be taller than the screen (very large text with zoom); unbounded, so the tab row
                // below the hero keeps its height and slides into view as the hero collapses.
                .wrapContentHeight(align = Alignment.Top, unbounded = true)
                .offset { IntOffset(0, heroOffset.floatValue.roundToInt()) }
                .scrollable(headerScroll, Orientation.Vertical, reverseDirection = true)
                .background(MaterialTheme.colorScheme.background),
        ) {
            HeroContent(
                data = data,
                goToWeb = goToWeb,
                onRatingsClick = { scope.launch { pagerState.animateScrollToPage(2) } },
                modifier = Modifier.padding(horizontal = side).onSizeChanged { heroPx.floatValue = it.height.toFloat() },
            )
            // Large text: when the widest label doesn't fit a third of the row, the tabs scroll sideways at their
            // natural width instead of breaking a word ("Communit-y").
            val widestTab = tabs.maxOf { rememberTextWidth(it, MaterialTheme.typography.titleSmall) }
            val tabsScroll = widestTab + TAB_LABEL_PADDING > contentWidth / tabs.size
            val tabRowModifier = Modifier.padding(horizontal = side).onSizeChanged { tabPx.floatValue = it.height.toFloat() }
            val tabItems: @Composable () -> Unit = {
                tabs.forEachIndexed { index, label ->
                    Tab(
                        selected = pagerState.currentPage == index,
                        onClick = { scope.launch { pagerState.animateScrollToPage(index) } },
                        text = { Text(label, maxLines = 1) },
                    )
                }
            }
            if (tabsScroll) {
                ScrollableTabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.background,
                    edgePadding = 0.dp,
                    modifier = tabRowModifier,
                    tabs = tabItems,
                )
            } else {
                TabRow(
                    selectedTabIndex = pagerState.currentPage,
                    containerColor = MaterialTheme.colorScheme.background,
                    modifier = tabRowModifier,
                    tabs = tabItems,
                )
            }
            // Condensed price bar — reserves height and fades in only as the hero collapses, so it doesn't
            // leave a blank band when the full hero (and its buy box) is visible.
            data.buyBox?.let { buyBox ->
                Box(modifier = Modifier.padding(horizontal = side).height(stickyHeight * collapseFraction).alpha(collapseFraction)) {
                    StickyPriceBar(buyBox = buyBox, gameId = data.gameId, gameTitle = data.title, goToWeb = goToWeb)
                }
            }
        }
    }
}

// ----- Hero + buy box -------------------------------------------------------------------------------------

@Composable
private fun HeroContent(
    data: GamePageData.Data,
    goToWeb: (url: String, gameTitle: String) -> Unit,
    onRatingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val igdb = data.igdbGameOrNull
    val coverModel: Any? = igdb?.coverImageId?.let { igdbImageUrl(it, IgdbImageSize.CoverBig) } ?: data.gameDetailsOrNull?.info?.artwork?.portrait
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = GameDealsCustomTheme.spacing.large, vertical = GameDealsCustomTheme.spacing.medium),
    ) {
    // Large text: with too little room for the title beside the cover, the title and ratings go under it.
    val titleRoom = rememberTextWidth(TITLE_SAMPLE, MaterialTheme.typography.titleLarge)
    val stacked = maxWidth - HERO_COVER_WIDTH - GameDealsCustomTheme.spacing.medium < titleRoom * STACK_AT
    Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium)) {
        val cover: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .width(HERO_COVER_WIDTH)
                    .aspectRatio(COVER_ASPECT_RATIO)
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(GameDealsCustomTheme.spacing.small)),
            ) {
                AsyncImage(
                    model = coverModel,
                    contentDescription = stringResource(Res.string.game_screen_game_image, data.title),
                    error = painterResource(CommonRes.drawable.videogame_thumb),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(GameDealsCustomTheme.spacing.small)),
                )
            }
        }
        val titleBlock: @Composable (Modifier) -> Unit = { blockModifier ->
            Column(modifier = blockModifier, verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small)) {
                Text(text = data.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                igdb?.firstReleaseDate?.let { instant ->
                    Text(text = stringResource(Res.string.game_details_released_label, formatReleaseDate(instant)), style = MaterialTheme.typography.bodyMedium)
                }
                // Compact ratings here; the full breakdown (with players/reviews) lives in the Community tab.
                if (igdb != null) RatingsRow(igdb, onClick = onRatingsClick)
            }
        }
        if (stacked) {
            cover()
            titleBlock(Modifier.fillMaxWidth())
        } else {
            Row(verticalAlignment = Alignment.Top) {
                cover()
                titleBlock(Modifier.padding(start = GameDealsCustomTheme.spacing.medium).weight(1f))
            }
        }
        data.buyBox?.let { HeroBuyBox(buyBox = it, gameId = data.gameId, gameTitle = data.title, goToWeb = goToWeb) }
    }
    }
}

/**
 * The hero "buy box": the single source of price truth. Shows the cheapest current deal (price + struck
 * regular price), its discount and store, and the [DealQuality] buy-signal. The whole card opens that deal
 * (same analytics + in-app browser path as a store row), merged into one spoken phrase for TalkBack.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroBuyBox(
    buyBox: BuyBoxState,
    gameId: String?,
    gameTitle: String,
    goToWeb: (url: String, gameTitle: String) -> Unit,
) {
    val analytics: Analytics = koinInject()
    val deal = buyBox.pair.deal
    val store = buyBox.pair.store
    val rowCd = stringResource(Res.string.game_screen_store_deal_row_description, store.storeName, deal.savings, deal.priceDenominated)
    val qualityTitle = buyBox.quality?.let { dealQualityTitle(it) }
    val mergedCd = stringResource(Res.string.game_page_buy_box_cd, deal.priceDenominated, qualityTitle ?: rowCd)
    Card(
        onClick = { openStoreDeal(analytics, gameId, store, deal, gameTitle, goToWeb) },
        modifier = Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = mergedCd },
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(GameDealsCustomTheme.spacing.large)) {
            // Large text: with too little room beside the discount, the discount joins the price line and the store
            // gets the full width.
            val storeLine = stringResource(Res.string.game_page_buy_box_store, store.storeName)
            val needed = rememberTextWidth(BUY_BOX_STORE_SAMPLE, MaterialTheme.typography.bodyMedium) +
                rememberTextWidth(DISCOUNT_SAMPLE, MaterialTheme.typography.labelLarge) + GameDealsCustomTheme.spacing.large * 2
            val stacked = maxWidth < needed
            val price: @Composable () -> Unit = {
                PriceBlock(
                    salePrice = deal.priceDenominated,
                    regularPrice = deal.retailPriceDenominated,
                    salePriceStyle = MaterialTheme.typography.headlineSmall,
                    horizontalAlignment = Alignment.Start,
                )
            }
            val details: @Composable () -> Unit = {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                    StoreIcon(storeName = store.storeName, iconUrl = store.iconUrl, iconSize = GameDealsCustomTheme.spacing.large, contentDescription = null)
                    // One line, shrinking a little and then shortening if it must, never breaking the store's name
                    // mid-word (the card's description reads it whole).
                    val storeSize = MaterialTheme.typography.bodyMedium.fontSize
                    Text(
                        text = storeLine,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        autoSize = TextAutoSize.StepBased(minFontSize = storeSize * 0.7f, maxFontSize = storeSize),
                    )
                }
                buyBox.quality?.let { BuyBoxQuality(it) }
            }
            if (stacked) {
                Column(verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        price()
                        DiscountBadge(discountPercent = deal.savings)
                    }
                    details()
                }
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.extraSmall)) {
                        price()
                        details()
                    }
                    DiscountBadge(discountPercent = deal.savings)
                }
            }
        }
    }
}

/** The colour-graded all-time-low buy signal line inside the buy box (replaces the old standalone callout). */
@Composable
private fun BuyBoxQuality(quality: DealQuality) {
    val color = when (quality.tier) {
        DealQuality.Tier.AllTimeLow -> MaterialTheme.colorScheme.tertiary
        DealQuality.Tier.NearLow -> MaterialTheme.colorScheme.primary
        DealQuality.Tier.Elevated -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Text(text = dealQualityTitle(quality), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = color)
}

@Composable
private fun dealQualityTitle(quality: DealQuality): String = stringResource(
    when (quality.tier) {
        DealQuality.Tier.AllTimeLow -> Res.string.game_page_deal_quality_all_time_low_title
        DealQuality.Tier.NearLow -> Res.string.game_page_deal_quality_near_low_title
        DealQuality.Tier.Elevated -> Res.string.game_page_deal_quality_elevated_title
    }
)

/** The condensed price bar that crossfades in beneath the tabs once the hero collapses. */
@Composable
private fun StickyPriceBar(
    buyBox: BuyBoxState,
    gameId: String?,
    gameTitle: String,
    goToWeb: (url: String, gameTitle: String) -> Unit,
) {
    val analytics: Analytics = koinInject()
    val deal = buyBox.pair.deal
    val store = buyBox.pair.store
    val rowCd = stringResource(Res.string.game_screen_store_deal_row_description, store.storeName, deal.savings, deal.priceDenominated)
    // Large text: the "Open deal" label drops before the price is cut (the whole bar opens the deal).
    val openLabel = stringResource(Res.string.game_page_buy_box_open)
    val showOpen = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >=
        rememberTextWidth("$PRICE_SAMPLE $PRICE_SAMPLE $DISCOUNT_SAMPLE $openLabel", MaterialTheme.typography.titleMedium) +
        GameDealsCustomTheme.spacing.large * 4
    Surface(color = MaterialTheme.colorScheme.surfaceVariant) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .clickable(role = Role.Button) { openStoreDeal(analytics, gameId, store, deal, gameTitle, goToWeb) }
                .clearAndSetSemantics { contentDescription = rowCd }
                .padding(horizontal = GameDealsCustomTheme.spacing.large),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.small),
        ) {
            StoreIcon(storeName = store.storeName, iconUrl = store.iconUrl, iconSize = GameDealsCustomTheme.spacing.large, contentDescription = null)
            PriceBlock(
                salePrice = deal.priceDenominated,
                regularPrice = deal.retailPriceDenominated,
                salePriceStyle = MaterialTheme.typography.titleMedium,
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.weight(1f),
            )
            DiscountBadge(discountPercent = deal.savings)
            if (showOpen) {
                Text(text = openLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

/** Records the click-through to a store (analytics) then opens the deal in the in-app browser. */
internal fun openStoreDeal(
    analytics: Analytics,
    gameId: String?,
    store: Store,
    deal: GameDetails.GameDeal,
    gameTitle: String,
    goToWeb: (url: String, gameTitle: String) -> Unit,
) {
    analytics.capture(
        AnalyticsEvents.DEAL_STORE_OPENED,
        mapOf(
            "game_id" to (gameId ?: ""),
            "store_id" to store.storeID,
            "store_name" to store.storeName,
            "discount_pct" to deal.savings,
        ),
    )
    goToWeb(deal.url, gameTitle)
}

@Composable
private fun NotFoundSection(modifier: Modifier, onBack: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(GameDealsCustomTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Text(
                modifier = Modifier.padding(GameDealsCustomTheme.spacing.large),
                text = stringResource(Res.string.game_not_found_message),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        TextButton(modifier = Modifier.fillMaxWidth(), onClick = onBack) { Text(stringResource(Res.string.game_details_no_match_back_button)) }
    }
}

@Composable
private fun NoMatchSection(modifier: Modifier, title: String, onSearch: () -> Unit, onBack: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(GameDealsCustomTheme.spacing.large),
        verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.large),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(GameDealsCustomTheme.spacing.large), verticalArrangement = Arrangement.spacedBy(GameDealsCustomTheme.spacing.medium)) {
                Text(modifier = Modifier.semantics { heading() }, text = stringResource(Res.string.game_details_no_match_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(text = stringResource(Res.string.game_details_no_match_message, title), style = MaterialTheme.typography.bodyMedium)
            }
        }
        FilledTonalButton(modifier = Modifier.fillMaxWidth(), onClick = onSearch) { Text(stringResource(Res.string.game_details_no_match_search_button)) }
        TextButton(modifier = Modifier.fillMaxWidth(), onClick = onBack) { Text(stringResource(Res.string.game_details_no_match_back_button)) }
    }
}

@Composable
private fun GamePagePreview(data: GamePageData) {
    GameDealsTheme {
        GamePageContent(
            data = data,
            isFavourite = false,
            isCollected = false,
            isIgnored = false,
            noteState = NoteState.Known(null),
            followedFranchiseIds = emptySet(),
            onBack = {},
            goToWeb = { _, _ -> },
            onSimilarGameClick = {},
            onSearchDealsByTitle = {},
            onShareDeal = { _, _, _ -> },
            onToggleFollowFranchise = { _, _ -> },
            onToggleFavourite = {},
            onToggleCollection = {},
            onToggleIgnore = {},
            onSaveNote = {},
            onDeleteNote = {},
            onRetry = {},
            onWarningTap = {},
            onPickerDismiss = {},
            onCandidatePicked = {},
            onBundleClick = {},
            onRegionsSelected = {},
            onRetrySection = {},
        )
    }
}

@Preview
@Composable
private fun GamePage_Loading_Preview() {
    GamePagePreview(GamePageData.Loading)
}

@Preview
@Composable
private fun GamePage_NoMatch_Preview() {
    GamePagePreview(GamePageData.NoMatch(title = "Some Obscure Game"))
}

@Preview
@Composable
private fun GamePage_NotFound_Preview() {
    GamePagePreview(GamePageData.NotFound)
}

@Preview
@Composable
private fun GamePage_Data_Preview() {
    GamePagePreview(GamePageData.Data(title = "Hades"))
}

/** How faint an action the game can't take looks (Material's disabled-content alpha). */
private const val UNAVAILABLE_ALPHA = 0.38f
