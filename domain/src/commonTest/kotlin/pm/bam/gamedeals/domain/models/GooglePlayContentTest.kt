package pm.bam.gamedeals.domain.models

import kotlinx.collections.immutable.persistentListOf
import pm.bam.gamedeals.testing.fixtures.giveaway
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class GooglePlayContentTest {

    @Test
    fun drops_android_only_giveaways() {
        val androidOnly = giveaway(id = 1, platforms = persistentListOf(GiveawayPlatform.ANDROID))
        val pc = giveaway(id = 2, platforms = persistentListOf(GiveawayPlatform.PC))

        assertEquals(listOf(pc), listOf(androidOnly, pc).withoutGooglePlayContent())
    }

    @Test
    fun removes_android_from_giveaways_on_other_platforms_too() {
        val mixed = giveaway(platforms = persistentListOf(GiveawayPlatform.PC, GiveawayPlatform.ANDROID, GiveawayPlatform.IOS))

        val result = listOf(mixed).withoutGooglePlayContent().single()

        assertEquals(listOf(GiveawayPlatform.PC, GiveawayPlatform.IOS), result.platforms)
    }

    @Test
    fun drops_giveaways_whose_text_mentions_google_play_or_android() {
        val inTitle = giveaway(id = 1, title = "Free Pack (Google Play) Giveaway")
        val inDescription = giveaway(id = 2, description = "Grab it on the Play Store before it ends.")
        val inInstructions = giveaway(id = 3, instructions = "1. Open the app on your ANDROID phone.")

        assertTrue(listOf(inTitle, inDescription, inInstructions).withoutGooglePlayContent().isEmpty())
    }

    @Test
    fun keeps_giveaways_that_only_contain_android_as_part_of_a_word() {
        val unrelated = giveaway(title = "Androids of the Deep Giveaway")

        assertEquals(listOf(unrelated), listOf(unrelated).withoutGooglePlayContent())
    }

    @Test
    fun keeps_giveaways_without_platforms() {
        val noPlatforms = giveaway(platforms = persistentListOf())

        assertEquals(listOf(noPlatforms), listOf(noPlatforms).withoutGooglePlayContent())
    }

    @Test
    fun shown_platforms_leave_out_android_only_when_hiding_google_play() {
        assertFalse(GiveawayPlatform.ANDROID in shownGiveawayPlatforms(hideGooglePlay = true))
        assertEquals(GiveawayPlatform.entries.size - 1, shownGiveawayPlatforms(hideGooglePlay = true).size)
        assertEquals(GiveawayPlatform.entries, shownGiveawayPlatforms(hideGooglePlay = false))
    }

    @Test
    fun drops_android_store_links_from_game_pages() {
        val steam = IgdbGame.IgdbWebsite("https://store.steampowered.com/app/1", IgdbGame.IgdbWebsite.Category.Steam)
        val android = IgdbGame.IgdbWebsite("https://play.google.com/store/apps/details?id=x", IgdbGame.IgdbWebsite.Category.Android)
        val untypedPlayLink = IgdbGame.IgdbWebsite("https://play.google.com/store/apps/details?id=y", IgdbGame.IgdbWebsite.Category.Other)

        assertEquals(listOf(steam), listOf(steam, android, untypedPlayLink).withoutGooglePlayLinks())
    }

    @Test
    fun drops_android_from_game_platform_names() {
        assertEquals(listOf("PC (Microsoft Windows)", "iOS"), listOf("PC (Microsoft Windows)", "Android", "iOS").withoutGooglePlayPlatforms())
    }
}
