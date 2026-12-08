package pm.bam.gamedeals.feature.home.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.toImmutableList
import pm.bam.gamedeals.domain.models.Deal
import pm.bam.gamedeals.domain.models.Store
import pm.bam.gamedeals.feature.home.ui.DealSwipeViewModel.State
import pm.bam.gamedeals.feature.home.ui.DealSwipeViewModel.Status

/**
 * The swipe deck with fixed cards and nothing behind it, for measuring how smoothly it moves in the optimised build.
 * The real deck needs a signed-in account, which a lab phone doesn't have. Only the benchmark build's swipe screen
 * (app/src/benchmarkRelease) calls this, so R8 removes it from the release app.
 */
@Composable
fun DealSwipeBenchmarkDeck(cards: List<Deal>, stores: ImmutableMap<Int, Store>) {
    var state by remember { mutableStateOf(State(status = Status.READY, cards = cards.toImmutableList())) }
    val dropTop: (Deal) -> Unit = { state = state.copy(cards = state.cards.drop(1).toImmutableList()) }
    DealSwipeContent(
        state = state,
        stores = stores,
        onBack = {}, onOpen = {},
        onSwipeRight = dropTop, onSwipeLeft = dropTop,
        onUndo = {}, onRetry = {}, onSignIn = {},
    )
}
