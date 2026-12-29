package pm.bam.gamedeals.feature.game.ui


import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.devices.DeviceFeature
import pm.bam.gamedeals.common.ui.devices.LocalDeviceFeature
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import pm.bam.gamedeals.common.ui.signals.LocalGameSignals
import pm.bam.gamedeals.domain.models.GameSignals
import pm.bam.gamedeals.domain.repositories.signals.GameSignalsRepository
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.domain.models.CopyPlatforms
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

    private fun show(
        load: DevicesLoad,
        checks: DeviceChecks? = null,
        answered: Boolean = false,
        computers: Boolean = false,
        stores: CopyPlatforms = CopyPlatforms.Unknown,
    ) {
        composeTestRule.setContent {
            GameDealsTheme {
                DevicesSectionContent(load = load, checks = checks, answered = answered, onPickDevices = { picks++ }, computers = computers, stores = stores)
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

    // Native Linux, but Valve calls it Unsupported on SteamOS: the card says both.
    @Test
    fun with_the_computers_on_the_card_lists_the_linux_and_mac_versions_beside_valves_word() {
        show(DevicesLoad.Loaded(DeviceRatings(deck = Verified, steamOs = Unsupported, machine = Playable, frame = NotTested, nativeLinux = true, mac = true)), computers = true)

        composeTestRule.onNodeWithText("SteamOS").assertIsDisplayed()
        composeTestRule.onNodeWithText("Unsupported").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native Linux version").assertIsDisplayed()
        composeTestRule.onNodeWithText("Mac version").assertIsDisplayed()
        composeTestRule.onAllNodesWithText("Yes").assertCountEquals(2)
        // Mac before Linux, as in the picker and on the rows.
        assertTrue("Mac comes first", top("Mac version") < top("Native Linux version"))
    }

    @Test
    fun a_mac_version_nobody_lists_is_left_out_rather_than_denied() {
        show(DevicesLoad.Loaded(DeviceRatings(Verified, Playable, Playable, NotTested)), computers = true)

        composeTestRule.onNodeWithText("Mac version").assertDoesNotExist()
        composeTestRule.onNodeWithText("No").assertIsDisplayed() // the Linux line, which Steam answers for every game
    }

    @Test
    fun a_game_not_on_steam_still_lists_what_its_stores_do() {
        show(DevicesLoad.NotOnSteam, computers = true, stores = CopyPlatforms.of(mac = true))

        composeTestRule.onNodeWithText("Mac version").assertIsDisplayed()
        composeTestRule.onNodeWithText("Native Linux version").assertDoesNotExist()
        composeTestRule.onNodeWithText("This game isn't on Steam, so Valve hasn't rated it.").assertIsDisplayed()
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

    // iPhone check, 17 Dec 2026: on a first visit the companion server may not have the game yet, so the card asks again
    // a minute later. Meanwhile it said ratings "aren't loading" and "for the Steam version", for a game not on Steam.
    @Test
    fun while_the_server_fetches_a_new_game_the_card_waits_quietly() {
        val signals = object : GameSignalsRepository {
            var calls = 0
            override suspend fun getSignals(gameIds: Collection<String>): Map<String, GameSignals> =
                if (++calls == 1) emptyMap() else mapOf("g1" to GameSignals(gameId = "g1", updatedEpochMs = 0, weeklyMaxCut = emptyList()))
        }
        composeTestRule.mainClock.autoAdvance = false
        composeTestRule.setContent {
            GameDealsTheme {
                CompositionLocalProvider(LocalDeviceFeature provides DeviceFeature(enabled = true), LocalGameSignals provides signals) {
                    DevicesSection(gameId = "g1", stores = CopyPlatforms.Unknown)
                }
            }
        }
        composeTestRule.mainClock.advanceTimeBy(5_000)

        composeTestRule.onNodeWithText("Plays on").assertExists()
        composeTestRule.onNodeWithText("Device ratings aren't loading right now.").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ratings from Valve, for the Steam version.").assertDoesNotExist()

        composeTestRule.mainClock.advanceTimeBy(65_000)

        composeTestRule.onNodeWithText("This game isn't on Steam, so Valve hasn't rated it.").assertExists()
        assertEquals(2, signals.calls)
    }

    // Pixel test pass, 15 Dec 2026: under "This game isn't on Steam" the card still said "for the Steam version".
    @Test
    fun a_game_not_on_steam_does_not_mention_a_steam_version() {
        show(DevicesLoad.NotOnSteam)
        composeTestRule.onNodeWithText("Ratings from Valve, for the Steam version.").assertDoesNotExist()
    }

    @Test
    fun the_prompt_asks_until_answered_then_offers_a_change() {
        show(DevicesLoad.Unavailable)
        composeTestRule.onNodeWithText("Device ratings aren't loading right now.").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play on one of these?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Pick your devices").performClick()
        assertEquals(1, picks)
    }

    // The card above it lists only Valve's devices, so "one of these" would tell a Windows player it isn't for them.
    @Test
    fun with_the_computers_on_the_prompt_asks_everyone() {
        show(DevicesLoad.Unavailable, computers = true)
        composeTestRule.onNodeWithText("Where do you play?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Play on one of these?").assertDoesNotExist()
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

    // iPhone design review, 11 Dec 2026, largest text: "Steam Machine" ran straight into "Playable" with no gap.
    @Test
    fun at_largest_text_each_rating_keeps_clear_of_its_device_name() {
        var width by mutableStateOf(LARGE_TEXT_WIDTH)
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                    Box(Modifier.width(width)) {
                        DevicesSectionContent(
                            load = DevicesLoad.Loaded(DeviceRatings(deck = Verified, steamOs = Playable, machine = Playable, frame = Unsupported, nativeLinux = true)),
                            checks = null,
                            answered = true,
                            onPickDevices = {},
                        )
                    }
                }
            }
        }
        val pairs = listOf(
            "Steam Deck" to "Verified",
            "SteamOS / Linux" to "Compatible",
            "Steam Machine" to "Playable",
            "Steam Frame" to "Unsupported",
            "Native Linux version" to "Yes",
        )
        val problems = mutableListOf<String>()
        // The narrowest phone up to a wide one; the iPhone 17 is 393 points wide.
        for (w in listOf(LARGE_TEXT_WIDTH, 320.dp, 360.dp, 393.dp, 411.dp)) {
            composeTestRule.runOnIdle { width = w }
            composeTestRule.waitForIdle()
            val density = composeTestRule.density
            // Every rating beside its name, or every rating under it: a mix of the two reads as uneven.
            val stackedLines = pairs.map { (name, rating) ->
                composeTestRule.onNodeWithText(rating, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.top >=
                    composeTestRule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.bottom - 1f
            }
            if (stackedLines.distinct().size > 1) problems += "$w: some ratings sit beside their name and some under it"
            for ((name, rating) in pairs) {
                val nameNode = composeTestRule.onNodeWithText(name, useUnmergedTree = true).fetchSemanticsNode()
                val ratingNode = composeTestRule.onNodeWithText(rating, useUnmergedTree = true).fetchSemanticsNode()
                val stacked = ratingNode.boundsInRoot.top >= nameNode.boundsInRoot.bottom - 1f
                val gap = ratingNode.boundsInRoot.left - (nameNode.boundsInRoot.left + nameNode.widestLine())
                val gapDp: Dp = with(density) { gap.toDp() }
                if (!stacked && gapDp < 8.dp) problems += "$w: \"$name\" and \"$rating\" are $gapDp apart"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    // iPhone design review, 11 Dec 2026, largest text: the checks' tick and info icons stayed small beside large text.
    @Test
    fun at_largest_text_the_check_icons_grow_with_the_text() {
        val checks = DeviceChecks(listOf(DeviceCheck("DefaultConfigurationIsPerformant", 4), DeviceCheck("SomethingNewValveAdded", 2)))
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                    // Scrolls like the game page: on a short phone (the 504 dp Fujitsu F-01L, Test Lab 12 Dec 2026) the
                    // section runs past the screen's bottom, where the last rows would otherwise get no height at all.
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        DevicesSectionContent(load = DevicesLoad.Loaded(DeviceRatings(Playable, Playable, Playable, NotTested)), checks = checks, answered = true, onPickDevices = {})
                    }
                }
            }
        }
        composeTestRule.onNodeWithText("Valve's Steam Deck checks").performClick()

        val icons = composeTestRule.onAllNodesWithTag(DEVICE_CHECK_ICON_TAG, useUnmergedTree = true).fetchSemanticsNodes()
        assertEquals(2, icons.size)
        for (icon in icons) {
            val height = with(composeTestRule.density) { icon.size.height.toDp() }
            // 20 at normal size. At 200% text it should grow like the text beside it: Android grows large sizes by less
            // than double (20 comes out about 34), so at least one and a half times.
            assertTrue("check icon is $height tall at 200% text", height >= 30.dp)
        }
    }

    // Large text: "Play on one of these?" was squeezed beside "Pick your devices" to a word or two a line.
    @Test
    fun at_largest_text_the_device_prompt_keeps_its_room() {
        var width by mutableStateOf(LARGE_TEXT_WIDTH)
        composeTestRule.setContent {
            GameDealsTheme {
                ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                    Box(Modifier.width(width)) {
                        DevicesSectionContent(load = DevicesLoad.Unavailable, checks = null, answered = false, onPickDevices = { picks++ })
                    }
                }
            }
        }
        val problems = mutableListOf<String>()
        for (w in listOf(LARGE_TEXT_WIDTH, 320.dp, 360.dp, 393.dp, 411.dp)) {
            composeTestRule.runOnIdle { width = w }
            composeTestRule.waitForIdle()
            val prompt = composeTestRule.onNodeWithText("Play on one of these?", useUnmergedTree = true).fetchSemanticsNode()
            val layouts = mutableListOf<TextLayoutResult>()
            prompt.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
            val lines = layouts.single().lineCount
            if (lines > 2) problems += "$w: the prompt takes $lines lines"
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
        composeTestRule.onNodeWithText("Pick your devices").assertIsDisplayed().performClick()
        assertEquals(1, picks)
    }

    private fun top(text: String): Float = composeTestRule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    private fun SemanticsNode.widestLine(): Float {
        val layouts = mutableListOf<TextLayoutResult>()
        config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
        val layout = layouts.single()
        return (0 until layout.lineCount).maxOf { layout.getLineRight(it) }
    }
}
