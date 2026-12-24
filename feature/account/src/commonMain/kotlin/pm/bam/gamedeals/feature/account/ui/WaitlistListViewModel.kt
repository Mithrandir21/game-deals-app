package pm.bam.gamedeals.feature.account.ui

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import pm.bam.gamedeals.common.links.ShareLinks
import pm.bam.gamedeals.common.ui.share.DealShareBuilder
import pm.bam.gamedeals.domain.models.CopyPlatforms
import pm.bam.gamedeals.domain.models.WaitlistDisplayItem
import pm.bam.gamedeals.domain.models.WaitlistDisplaySnapshot
import pm.bam.gamedeals.domain.models.thumbnail
import pm.bam.gamedeals.domain.repositories.collection.CollectionRepository
import pm.bam.gamedeals.domain.repositories.games.GamesRepository
import pm.bam.gamedeals.domain.repositories.ignored.IgnoredRepository
import pm.bam.gamedeals.domain.repositories.region.RegionRepository
import pm.bam.gamedeals.domain.repositories.stores.StoresRepository
import pm.bam.gamedeals.domain.repositories.waitlist.WaitlistRepository
import pm.bam.gamedeals.logging.Logger
import pm.bam.gamedeals.logging.featureflags.FeatureFlag
import pm.bam.gamedeals.logging.featureflags.FeatureFlags
import pm.bam.gamedeals.logging.runCatchingLogged

/** The available sort orders for the Waitlist "buy-decision dashboard". */
internal enum class WaitlistSort {
    RECENTLY_ADDED, BIGGEST_DISCOUNT, PRICE_LOW_HIGH, NOW_AT_LOWEST;

    fun comparator(): Comparator<WaitlistRowUi> = when (this) {
        RECENTLY_ADDED -> compareByDescending<WaitlistRowUi> { it.addedEpochMs ?: Long.MIN_VALUE }.thenBy { it.title.lowercase() }
        BIGGEST_DISCOUNT -> compareByDescending<WaitlistRowUi> { it.discountPercent }.thenBy { it.title.lowercase() }
        // No-deal rows (null price) sort last via MAX_VALUE, then ascending price, then title.
        PRICE_LOW_HIGH -> compareBy<WaitlistRowUi> { it.bestPriceValue ?: Double.MAX_VALUE }.thenBy { it.title.lowercase() }
        NOW_AT_LOWEST -> compareByDescending<WaitlistRowUi> { it.isAtHistoricalLow }
            .thenByDescending { it.discountPercent }
            .thenBy { it.title.lowercase() }
    }
}

@Immutable
internal data class WaitlistRowUi(
    val gameId: String,
    val title: String,
    val imageUrl: String?,
    val addedEpochMs: Long?,
    val salePrice: String?,
    val regularPrice: String?,
    val discountPercent: Int,
    val storeName: String?,
    val storeIconUrl: String?,
    val hasVoucher: Boolean,
    val isNewHistoricalLow: Boolean,
    val isStoreLow: Boolean,
    val isAtHistoricalLow: Boolean,
    /** Raw best price for price sorting; null when there is no (shown) deal. */
    val bestPriceValue: Double?,
    /** The systems the best price's store lists for its copy. */
    val platforms: CopyPlatforms = CopyPlatforms.Unknown,
)

@Immutable
internal data class WaitlistUiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val refreshFailed: Boolean = false,
    val sort: WaitlistSort = WaitlistSort.RECENTLY_ADDED,
    val rows: ImmutableList<WaitlistRowUi> = persistentListOf(),
    /** True when the waitlist can be shared as a link (share links are on). The button also needs rows. */
    val shareEnabled: Boolean = false,
    /** The games picked to share, in the order picked, while the share picker is open; null when it is closed. */
    val sharePicked: ImmutableList<String>? = null,
) {
    val canShare: Boolean get() = shareEnabled && rows.isNotEmpty()
}

internal sealed interface WaitlistEvent {
    /** Hand [link] (a `gamedeals.bam.pm/w/…` wishlist link) to the share sheet. */
    data class ShareWishlist(val link: String) : WaitlistEvent
}

/**
 * Backs the Waitlist sub-screen as a buy-decision dashboard. The enriched + priced snapshot
 * ([WaitlistRepository.observeWaitlistDisplay]) renders instantly (cache-first), filtered live by the
 * auth-gated id set so an un-waitlist removal vanishes with no refetch. A refresh runs on open and on region
 * change (prices are region-specific — a stale region suppresses prices until the refresh lands). Store icons
 * are resolved by shop name from [StoresRepository]. Sorting is purely in-memory over the cached list.
 */
internal class WaitlistListViewModel(
    private val waitlistRepository: WaitlistRepository,
    private val storesRepository: StoresRepository,
    private val regionRepository: RegionRepository,
    gamesRepository: GamesRepository,
    collectionRepository: CollectionRepository,
    ignoredRepository: IgnoredRepository,
    dealShareBuilder: DealShareBuilder,
    featureFlags: FeatureFlags,
    private val logger: Logger,
) : ViewModel() {

    /** Tapping a row opens the shared game-centric peek sheet (same as Home/Deals/Discover). */
    val peek = GamePeekDelegate(
        viewModelScope, gamesRepository, storesRepository, waitlistRepository,
        collectionRepository, ignoredRepository, dealShareBuilder, logger,
    )

    val uiState: StateFlow<WaitlistUiState>
        field = MutableStateFlow(WaitlistUiState(loading = true, shareEnabled = featureFlags.isEnabled(FeatureFlag.WishlistLinks)))

    val events: SharedFlow<WaitlistEvent>
        field = MutableSharedFlow<WaitlistEvent>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    private val sort = MutableStateFlow(WaitlistSort.RECENTLY_ADDED)

    // viewModelScope launches on the Main dispatcher (single-threaded), so a plain flag suffices.
    private var refreshInFlight = false

    init {
        refresh()
        // The share button follows its remote switch while the screen is open.
        viewModelScope.launch {
            featureFlags.observe(FeatureFlag.WishlistLinks).collect { on ->
                // Switched off with the picker open: close it, so nothing more is shared.
                uiState.update { it.copy(shareEnabled = on, sharePicked = if (on) it.sharePicked else null) }
            }
        }
        // Re-price when the user changes region (the first emission is the current region — skip it).
        viewModelScope.launch {
            regionRepository.observeSelectedCountry().drop(1).collect { refresh() }
        }
        viewModelScope.launch {
            // Shop icons are decoration: the store list throws when its first fetch fails with nothing cached (offline, or
            // ITAD down), and that must not stop the list itself from showing, so it starts empty and fails to empty.
            val storeIcons = storesRepository.observeStores()
                .map { stores -> stores.associate { it.storeName to it.iconUrl } }
                .onStart { emit(emptyMap()) }
                .catch { emit(emptyMap()) }
            combine(
                waitlistRepository.observeWaitlistDisplay(),
                waitlistRepository.observeWaitlistIds(),
                sort,
                regionRepository.observeSelectedCountry(),
                storeIcons,
            ) { snapshot, ids, sortOrder, country, icons ->
                Content(snapshot, ids.toSet(), sortOrder, country.code, icons)
            }.collect { content ->
                // A game added elsewhere (e.g. the peek sheet) shows up in the id set before the snapshot —
                // pull a fresh snapshot once so its row (and price) appears.
                if (content.snapshot != null && !content.snapshotCoversIds()) refresh()
                uiState.update {
                    it.copy(
                        // Not after a failed first load: nothing else would end the spinner.
                        loading = content.ids.isNotEmpty() && content.snapshot == null && !it.refreshFailed,
                        sort = content.sort,
                        rows = content.rows(),
                    )
                }
            }
        }
    }

    fun setSort(value: WaitlistSort) {
        sort.value = value
    }

    /** Opens the share picker with nothing picked: sharing is outward, so every game on the link is a choice. */
    fun openSharePicker() {
        if (uiState.value.canShare) uiState.update { it.copy(sharePicked = persistentListOf()) }
    }

    fun closeSharePicker() {
        uiState.update { it.copy(sharePicked = null) }
    }

    /** Picks or unpicks [gameId]; once [ShareLinks.MAX_WISHLIST_GAMES] are picked, more picks are ignored. */
    fun toggleSharePick(gameId: String) {
        uiState.update { state ->
            val picked = state.sharePicked ?: return@update state
            val next = when {
                gameId in picked -> picked - gameId
                picked.size < ShareLinks.MAX_WISHLIST_GAMES -> picked + gameId
                else -> picked
            }
            state.copy(sharePicked = next.toImmutableList())
        }
    }

    /** Shares a link to the picked games (any no longer on the waitlist dropped) and closes the picker. */
    fun shareWishlist() {
        val state = uiState.value
        if (!state.shareEnabled) return
        val onList = state.rows.map { it.gameId }.toSet()
        val link = ShareLinks.wishlist(state.sharePicked.orEmpty().filter { it in onList }) ?: return
        events.tryEmit(WaitlistEvent.ShareWishlist(link))
        closeSharePicker()
    }

    private fun refresh() {
        if (refreshInFlight) return
        refreshInFlight = true
        viewModelScope.launch {
            uiState.update { it.copy(refreshing = true) }
            val failed = runCatchingLogged(logger) { waitlistRepository.refreshWaitlistDisplay() }
                .isFailure
            // On success the snapshot flow drives `loading` false via combine; on a failed *cold* load
            // (no cache) nothing re-emits, so clear the spinner here to avoid it spinning forever.
            uiState.update { it.copy(refreshing = false, refreshFailed = failed, loading = if (failed) false else it.loading) }
            refreshInFlight = false
        }
    }

    private data class Content(
        val snapshot: WaitlistDisplaySnapshot?,
        val ids: Set<String>,
        val sort: WaitlistSort,
        val regionCode: String,
        val icons: Map<String, String>,
    ) {
        fun snapshotCoversIds(): Boolean =
            snapshot != null && snapshot.items.map { it.gameId }.toSet().containsAll(ids)

        fun rows(): ImmutableList<WaitlistRowUi> {
            if (ids.isEmpty() || snapshot == null) return persistentListOf()
            val suppressPrices = snapshot.regionCode != regionCode
            return snapshot.items
                .filter { it.gameId in ids }
                .map { it.toRowUi(icons, suppressPrices) }
                .sortedWith(sort.comparator())
                .toImmutableList()
        }
    }
}

private fun WaitlistDisplayItem.toRowUi(iconsByStore: Map<String, String>, suppressPrices: Boolean): WaitlistRowUi {
    val showPrice = hasDeal && !suppressPrices
    return WaitlistRowUi(
        gameId = gameId,
        title = title,
        imageUrl = artwork.thumbnail,
        addedEpochMs = addedEpochMs,
        salePrice = if (showPrice) bestPriceDenominated else null,
        regularPrice = if (showPrice) bestRegularDenominated else null,
        discountPercent = if (showPrice) (discountPercent ?: 0) else 0,
        storeName = if (showPrice) bestShopName else null,
        storeIconUrl = if (showPrice) bestShopName?.let { iconsByStore[it]?.takeIf(String::isNotBlank) } else null,
        hasVoucher = showPrice && hasVoucher,
        isNewHistoricalLow = showPrice && isNewHistoricalLow,
        isStoreLow = showPrice && isStoreLow,
        isAtHistoricalLow = showPrice && isAtHistoricalLow,
        bestPriceValue = if (showPrice) bestPriceValue else null,
        platforms = if (showPrice) platforms else CopyPlatforms.Unknown,
    )
}
