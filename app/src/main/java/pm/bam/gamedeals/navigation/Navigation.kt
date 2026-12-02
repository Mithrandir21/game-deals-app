package pm.bam.gamedeals.navigation

import androidx.navigation.NavHostController
import pm.bam.gamedeals.common.navigation.Destination
import pm.bam.gamedeals.common.navigation.SearchController
import pm.bam.gamedeals.domain.models.IgdbTagFilter


/**
 * Models the navigation actions in the app.
 *
 * All navigation calls use type-safe [Destination] instances rather than string routes,
 * so that argument types and names are checked at compile time.
 */
internal class NavigationActions(private val navController: NavHostController) {

    fun navigateHome() = navigateTopLevel(Destination.Home)

    fun navigateToWinterSaleGuide() { navController.navigate(Destination.WinterSaleGuide) }

    fun navigateToWinterSaleForYou() { navController.navigate(Destination.WinterSaleForYou) }

    fun navigateToYearInDeals() { navController.navigate(Destination.YearInDeals) }

    fun navigateToDealSwipe() { navController.navigate(Destination.DealSwipe) }

    fun navigateToWinterSaleList(shelf: String, saleEndEpochMillis: Long) {
        navController.navigate(Destination.WinterSaleList(shelf, saleEndEpochMillis))
    }

    /** Open the onboarding carousel as a pushed screen (the Account hub's "How it works" replay). */
    fun navigateToOnboarding() {
        navController.navigate(Destination.Onboarding)
    }

    /**
     * Leave the onboarding carousel. On a replay it pops back to wherever it was launched from (e.g. the
     * Account hub); on first run — where Onboarding is the start destination and nothing is behind it —
     * it instead opens Home and drops Onboarding from the back stack so a back press exits the app.
     */
    fun finishOnboarding() {
        val popped = navController.popBackStack()
        if (!popped) {
            navController.navigate(Destination.Home) {
                popUpTo(Destination.Onboarding) { inclusive = true }
            }
        }
    }

    /**
     * Navigate to a top-level (bottom-nav tab) [destination] with the standard tab back-stack
     * behaviour (epic #219): pop up to Home saving state, single-top, and
     * restore the tab's previously saved state. Used by the [pm.bam.gamedeals.common.ui.shell]
     * `NavigationBar` so re-selecting a tab restores its scroll/stack rather than stacking copies.
     */
    fun navigateTopLevel(destination: Destination) {
        navController.navigate(destination) {
            // Pop up to Home, not the graph's start destination: on first run that is Onboarding, which is no longer on the stack.
            popUpTo(Destination.Home) {
                saveState = true
            }
            // Avoid multiple copies of the same destination when re-selecting the same item
            launchSingleTop = true
            // Restore state when re-selecting a previously selected item
            restoreState = true
        }
    }

    fun navigateToStore(storeId: Int) {
        navController.navigate(Destination.Store(storeId)) {
            restoreState = storeId == 0
        }
    }

    /** A friend's shared wishlist link. */
    fun navigateToSharedWishlist(gameIds: List<String>) {
        navController.navigate(Destination.SharedWishlist(gameIds.joinToString(",")))
    }

    fun navigateToGame(gameId: String) {
        navController.navigate(Destination.Game(gameId)) {
            restoreState = gameId.isEmpty()
        }
    }

    /** Open the Account hub's Notifications sub-screen (e.g. from a tapped bundled waitlist alert). */
    fun navigateToNotifications() {
        navController.navigate(Destination.Notifications)
    }

    /** Open one day's in-app notification detail (the games + deals notified that day). */
    fun navigateToNotificationDay(date: String) {
        navController.navigate(Destination.NotificationDay(date))
    }

    /** Open the Followed-series screen (e.g. from a tapped bundled followed-franchise alert). */
    fun navigateToFollowedSeries() {
        navController.navigate(Destination.FollowedSeriesList)
    }

    /** Open the Waitlist list (from the Home account stat card). Registered under the shared NavHost. */
    fun navigateToWaitlist() {
        navController.navigate(Destination.WaitlistList)
    }

    /** Open the Collection list (from the Home account stat card). Registered under the shared NavHost. */
    fun navigateToCollection() {
        navController.navigate(Destination.CollectionList)
    }

    fun navigateToGameDetails(steamAppId: Int, title: String? = null) {
        navController.navigate(Destination.GameDetails(steamAppId, title))
    }

    fun navigateToGameDetailsByTitle(title: String) {
        navController.navigate(Destination.GameDetailsByTitle(title))
    }

    /**
     * Search lives on the Deals tab (Search was merged into Deals): switch to the tab with the standard
     * tab back-stack behaviour, then run [query] there. Used by the app-shell toolbar search submit and
     * the Game Page's "search by title" deep-link.
     */
    fun searchDeals(query: String) {
        navigateTopLevel(Destination.Deals)
        // Restoring the tab also restores any game page opened from it, which would cover the results.
        navController.popBackStack(Destination.Deals, inclusive = false)
        SearchController.search(query)
    }

    /** Clear the active search (the app-shell toolbar search field was closed). */
    fun clearSearch() = SearchController.clear()

    fun navigateToBundles() {
        navController.navigate(Destination.Bundles) {
            restoreState = true
        }
    }

    fun navigateToBundleDetail(bundleId: Int) {
        navController.navigate(Destination.BundleDetail(bundleId))
    }

    /** Open the tag-discovery picker (epic #307), from the Deals tab affordance. */
    fun navigateToDiscover() {
        navController.navigate(Destination.Discover)
    }

    /** Open the tag-discovery results for [filter] — encodes each dimension's ids as a comma-joined arg. */
    fun navigateToDiscoverResults(filter: IgdbTagFilter) {
        navController.navigate(
            Destination.DiscoverResults(
                genreIds = filter.genreIds.joinToString(","),
                themeIds = filter.themeIds.joinToString(","),
                gameModeIds = filter.gameModeIds.joinToString(","),
                perspectiveIds = filter.perspectiveIds.joinToString(","),
                keywordIds = filter.keywordIds.joinToString(","),
            )
        )
    }

}
