package pm.bam.gamedeals.feature.game.ui


import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.DeviceCheck
import pm.bam.gamedeals.domain.models.DeviceChecks
import pm.bam.gamedeals.domain.models.DeviceRating.NotTested
import pm.bam.gamedeals.domain.models.DeviceRating.Playable
import pm.bam.gamedeals.domain.models.DeviceRating.Unsupported
import pm.bam.gamedeals.domain.models.DeviceRating.Verified
import pm.bam.gamedeals.domain.models.DeviceRatings

// Steam Deck and Linux: the game page's "Plays on" section, as everyone sees it while the feature is on.
class GamePageDevicesSectionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private var picks = 0

    private fun show(load: DevicesLoad, checks: DeviceChecks? = null, answered: Boolean = false) {
        composeTestRule.setContent {
            GameDealsTheme {
                DevicesSectionContent(load = load, checks = checks, answered = answered, onPickDevices = { picks++ })
            }
        }
    }

    @Test
    fun valves_rating_shows_for_every_device_with_compatible_for_steamos_and_the_linux_fact() {
        show(DevicesLoad.Loaded(DeviceRatings(deck = Verified, steamOs = Playable, machine = Unsupported, frame = NotTested, nativeLinux = true)))

        composeTestRule.onNodeWithText("Plays on").assertIsDisplayed()
        composeTestRule.onNodeWithText("Verified").assertIsDisplayed()
        composeTestRule.onNodeWithText("Compatible").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unsupported").assertIsDisplayed()
        composeTestRule.onNodeWithText("Not rated").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native Linux version").assertIsDisplayed()
        composeTestRule.onNodeWithText("Yes").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ratings from Valve, for the Steam version.").assertIsDisplayed()
    }

    @Test
    fun valves_checks_open_on_tap_and_a_failed_one_without_wording_still_shows() {
        val checks = DeviceChecks(
            listOf(
                DeviceCheck("DefaultConfigurationIsPerformant", 4),
                DeviceCheck("SomethingNewValveAdded", 2),
                DeviceCheck("SomeUnknownPass", 4),
            ),
        )
        show(DevicesLoad.Loaded(DeviceRatings(Playable, Playable, Playable, NotTested)), checks)

        composeTestRule.onNodeWithText("Valve's Steam Deck checks").performClick()

        composeTestRule.onNodeWithText("Runs well with the default graphics settings").assertIsDisplayed()
        composeTestRule.onNodeWithText("Valve noted a problem; see the game's Steam page").assertIsDisplayed()
        composeTestRule.onNodeWithText("Hide Valve's checks").assertIsDisplayed()
    }

    @Test
    fun a_dlc_says_its_ratings_are_the_base_games() {
        show(DevicesLoad.Loaded(DeviceRatings(Verified, Playable, Verified, NotTested, fromBaseGame = true)))
        composeTestRule.onNodeWithText("Valve doesn't rate DLC, so these are the base game's ratings.").assertIsDisplayed()
    }

    @Test
    fun each_missing_state_says_why() {
        show(DevicesLoad.NotOnSteam)
        composeTestRule.onNodeWithText("This game isn't on Steam, so Valve hasn't rated it.").assertIsDisplayed()
    }

    @Test
    fun the_prompt_asks_until_answered_then_offers_a_change() {
        show(DevicesLoad.Unavailable)
        composeTestRule.onNodeWithText("Device ratings aren't loading right now.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play on one of these?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pick your devices").performClick()
        assertEquals(1, picks)
    }

    @Test
    fun once_answered_it_offers_to_change_devices() {
        show(DevicesLoad.NotYet, answered = true)
        composeTestRule.onNodeWithText("Valve's ratings for this game haven't been fetched yet. Check back in an hour.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Change my devices").performClick()
        assertEquals(1, picks)
    }
}
