package pm.bam.gamedeals.domain.repositories.notifications

import pm.bam.gamedeals.common.navigation.NotificationRoute
import pm.bam.gamedeals.domain.models.NotificationDealGame
import pm.bam.gamedeals.domain.models.NotificationShopDeal
import kotlin.test.Test
import kotlin.test.assertEquals

// What the iPhone shows for each kind of alert: the exact text, where a tap goes, and which action buttons it gets.
class IosAlertSummariesTest {

    @Test
    fun a_waitlist_drop_reads_game_cut_and_price_and_opens_notifications_with_its_buttons() {
        val summaries = iosAlertSummaries(listOf(waitlistAlert("n1", game("hades", "Hades", deal("$4.99", 4.99, cut = 80)))))

        assertEquals(
            listOf(
                IosAlertSummary(
                    kind = AlertKind.WAITLIST,
                    identifier = "waitlist_summary",
                    title = "Waitlist price drops",
                    body = "Hades · -80% · $4.99",
                    route = NotificationRoute.Notifications,
                    category = WAITLIST_CATEGORY_ID,
                    analyticsKind = "waitlist",
                    count = 1,
                ),
            ),
            summaries,
        )
    }

    @Test
    fun a_game_that_dropped_twice_in_one_poll_is_one_line_at_its_cheapest_price() {
        val summaries = iosAlertSummaries(
            listOf(
                waitlistAlert("n1", game("hades", "Hades", deal("$9.99", 9.99, cut = 60)), game("tunic", "Tunic", deal("$14.99", 14.99, cut = 50))),
                waitlistAlert("n2", game("hades", "Hades", deal("$4.99", 4.99, cut = 80))),
            ),
        )

        assertEquals("Hades · -80% · $4.99\nTunic · -50% · $14.99", summaries.single().body)
        assertEquals(2, summaries.single().count)
    }

    @Test
    fun a_game_whose_deal_has_ended_says_so_rather_than_showing_a_price() {
        val summaries = iosAlertSummaries(listOf(waitlistAlert("n1", game("hades", "Hades"))))

        assertEquals("Hades · deal expired", summaries.single().body)
    }

    @Test
    fun past_six_games_the_rest_are_summed_up() {
        val games = (1..8).map { game("g$it", "Game $it", deal("$$it.00", it.toDouble(), cut = 50)) }

        val body = iosAlertSummaries(listOf(waitlistAlert("n1", *games.toTypedArray()))).single().body

        assertEquals((1..6).joinToString("\n") { "Game $it · -50% · $$it.00" } + "\n+2 more", body)
    }

    @Test
    fun exactly_six_games_are_all_listed() {
        val games = (1..6).map { game("g$it", "Game $it", deal("$$it.00", it.toDouble(), cut = 50)) }

        val body = iosAlertSummaries(listOf(waitlistAlert("n1", *games.toTypedArray()))).single().body

        assertEquals((1..6).joinToString("\n") { "Game $it · -50% · $$it.00" }, body)
    }

    @Test
    fun waitlist_alerts_without_games_fall_back_to_a_count() {
        val summaries = iosAlertSummaries(listOf(waitlistAlert("n1"), waitlistAlert("n2")))

        assertEquals("2 new deals", summaries.single().body)
    }

    @Test
    fun followed_series_deals_list_each_game_once_and_open_followed_series_with_its_buttons() {
        val summaries = iosAlertSummaries(
            listOf(
                seriesAlert("hades-2", "Hades II is 30% off in the Hades series"),
                seriesAlert("hades-2", "Hades II is 30% off in the Hades series (again)"),
                seriesAlert("pyre", "Pyre is 75% off in the Supergiant series"),
            ),
        )

        val summary = summaries.single()
        assertEquals("Followed-series deals", summary.title)
        assertEquals("Hades II is 30% off in the Hades series\nPyre is 75% off in the Supergiant series", summary.body)
        assertEquals(NotificationRoute.FollowedSeries, summary.route)
        assertEquals(FRANCHISE_CATEGORY_ID, summary.category)
        assertEquals("franchise_summary", summary.identifier)
        assertEquals(2, summary.count)
    }

    @Test
    fun bundle_and_giveaway_alerts_each_get_a_summary_without_buttons() {
        val summaries = iosAlertSummaries(
            listOf(
                kindAlert(AlertKind.WAITLIST_GIVEAWAY, "Tunic is free on Epic"),
                kindAlert(AlertKind.WAITLIST_BUNDLE, "Hades is in the Humble Indie Bundle"),
                kindAlert(AlertKind.WAITLIST_BUNDLE, "Hades is in the Humble Indie Bundle"),
            ),
        )

        assertEquals(listOf(AlertKind.WAITLIST_BUNDLE, AlertKind.WAITLIST_GIVEAWAY), summaries.map { it.kind })
        val (bundles, giveaways) = summaries
        assertEquals("Waitlisted games in bundles", bundles.title)
        assertEquals("Hades is in the Humble Indie Bundle", bundles.body)
        assertEquals(NotificationRoute.Bundles, bundles.route)
        assertEquals(null, bundles.category)
        assertEquals("Waitlisted games for free", giveaways.title)
        assertEquals("Tunic is free on Epic", giveaways.body)
        assertEquals(NotificationRoute.Giveaways, giveaways.route)
        assertEquals(null, giveaways.category)
    }

    @Test
    fun every_kind_posts_once_in_a_fixed_order_and_no_alerts_post_nothing() {
        val summaries = iosAlertSummaries(
            listOf(
                kindAlert(AlertKind.WAITLIST_GIVEAWAY, "free"),
                seriesAlert("pyre", "Pyre is 75% off"),
                kindAlert(AlertKind.WAITLIST_BUNDLE, "bundle"),
                waitlistAlert("n1", game("hades", "Hades", deal("$4.99", 4.99, cut = 80))),
            ),
        )

        assertEquals(
            listOf("waitlist_summary", "franchise_summary", "bundle_watch_bundles", "bundle_watch_giveaways"),
            summaries.map { it.identifier },
        )
        assertEquals(emptyList(), iosAlertSummaries(emptyList()))
    }

    private fun waitlistAlert(id: String, vararg games: NotificationDealGame) =
        PendingNotificationAlert(notificationId = id, title = "Waitlist", games = games.toList())

    private fun seriesAlert(gameId: String, title: String) =
        PendingNotificationAlert(notificationId = "series-$title", title = title, games = emptyList(), gameId = gameId)

    private fun kindAlert(kind: AlertKind, title: String) =
        PendingNotificationAlert(notificationId = "$kind-$title", title = title, games = emptyList(), kind = kind)

    private fun game(id: String, title: String, vararg deals: NotificationShopDeal) = NotificationDealGame(gameId = id, title = title, deals = deals.toList())

    private fun deal(price: String, value: Double, cut: Int) = NotificationShopDeal(
        shopName = "Steam",
        salePriceValue = value,
        salePriceDenominated = price,
        regularPriceDenominated = null,
        cutPercent = cut,
        url = "https://itad.link/x",
    )
}
