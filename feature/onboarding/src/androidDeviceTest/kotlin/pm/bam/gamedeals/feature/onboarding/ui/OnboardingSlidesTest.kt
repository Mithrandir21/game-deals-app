package pm.bam.gamedeals.feature.onboarding.ui

import pm.bam.gamedeals.testing.largetext.assertTextFits
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_WIDTH
import pm.bam.gamedeals.testing.largetext.LARGE_TEXT_FONT_SCALE
import pm.bam.gamedeals.common.ui.layout.ProvideTextScale
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import pm.bam.gamedeals.common.ui.theme.GameDealsTheme
import pm.bam.gamedeals.domain.models.Country
import pm.bam.gamedeals.feature.onboarding.generated.resources.Res
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_done
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_decline
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_denied
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_enable
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_enabled
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_notifications_off
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_open_settings
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_page_indicator
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_action
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signin_signed_in_as
import pm.bam.gamedeals.feature.onboarding.generated.resources.onboarding_signing_in

/**
 * Device (Compose UI) tests for the onboarding slides whose visible state and accessibility semantics have
 * been bug-prone. They render the (test-visible `internal`) slide composables directly with controlled
 * inputs, so the notification-permission state is deterministic rather than coupled to the host device.
 */
class OnboardingSlidesTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val us = Country("US", "United States", "USD")
    private val gb = Country("GB", "United Kingdom", "GBP")

    private lateinit var sem: Semantics

    // --- Notifications slide ------------------------------------------------------------------------

    @Test
    fun at_200_percent_text_on_the_narrowest_width_the_step_controls_fit() {
        setContent {
            ProvideTextScale(LARGE_TEXT_FONT_SCALE) {
                Box(Modifier.width(LARGE_TEXT_WIDTH)) {
                    BottomControls(currentPage = 2, pageCount = 7, canAdvance = true, onBack = {}, onNext = {})
                }
            }
        }

        composeTestRule.onNodeWithContentDescription("Step 3 of 7").assertExists()
        composeTestRule.assertTextFits()
    }

    @Test
    fun notifications_undecided_forces_an_allow_or_decline_choice() {
        var allowed = false
        var declined = false
        setContent {
            NotificationsSlide(
                decided = false, declined = false, permissionGranted = false,
                onAllow = { allowed = true }, onDecline = { declined = true }, onOpenSettings = {},
            )
        }

        // Both choices are present and reachable; no confirmation or settings deep-link yet.
        composeTestRule.onNodeWithText(sem.turnOn).assertIsDisplayed()
        composeTestRule.onNodeWithText(sem.notifDecline).assertIsDisplayed()
        composeTestRule.onNodeWithText(sem.alertsOn).assertDoesNotExist()
        composeTestRule.onNodeWithText(sem.openSettings).assertDoesNotExist()

        composeTestRule.onNodeWithText(sem.notifDecline).performClick()
        assertTrue(declined && !allowed)
    }

    @Test
    fun notifications_allowed_and_granted_shows_alerts_on_only() {
        setContent {
            NotificationsSlide(
                decided = true, declined = false, permissionGranted = true,
                onAllow = {}, onDecline = {}, onOpenSettings = {},
            )
        }

        composeTestRule.onNodeWithText(sem.alertsOn).assertIsDisplayed()
        composeTestRule.onNodeWithText(sem.turnOn).assertDoesNotExist()
        composeTestRule.onNodeWithText(sem.openSettings).assertDoesNotExist()
    }

    @Test
    fun notifications_declined_shows_status_and_no_choice() {
        setContent {
            NotificationsSlide(
                decided = true, declined = true, permissionGranted = false,
                onAllow = {}, onDecline = {}, onOpenSettings = {},
            )
        }

        // The "off" status is a polite live region so the change reaches TalkBack.
        composeTestRule.onNodeWithText(sem.off)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeTestRule.onNodeWithText(sem.turnOn).assertDoesNotExist()
        composeTestRule.onNodeWithText(sem.openSettings).assertDoesNotExist()
    }

    @Test
    fun notifications_allowed_but_blocked_offers_open_settings() {
        var opened = false
        setContent {
            NotificationsSlide(
                decided = true, declined = false, permissionGranted = false,
                onAllow = {}, onDecline = {}, onOpenSettings = { opened = true },
            )
        }

        composeTestRule.onNodeWithText(sem.denied)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        composeTestRule.onNodeWithText(sem.turnOn).assertDoesNotExist()

        composeTestRule.onNodeWithText(sem.openSettings).assertIsDisplayed().performClick()
        assertTrue(opened)
    }

    // --- Sign-in slide ------------------------------------------------------------------------------

    @Test
    fun signin_signed_out_shows_sign_in_action() {
        setContent { SignInSlide(loggedIn = false, username = "", signingIn = false, onSignIn = {}, onLater = {}) }

        composeTestRule.onNodeWithText(sem.signInAction).assertIsDisplayed()
        composeTestRule.onNodeWithText(sem.signedInAsBob).assertDoesNotExist()
    }

    @Test
    fun signin_signed_in_shows_confirmation_and_done() {
        var done = false
        setContent { SignInSlide(loggedIn = true, username = "bob", signingIn = false, onSignIn = {}, onLater = { done = true }) }

        composeTestRule.onNodeWithText(sem.signedInAsBob).assertIsDisplayed()
        composeTestRule.onNodeWithText(sem.signInAction).assertDoesNotExist()

        composeTestRule.onNodeWithText(sem.done).assertIsDisplayed().performClick()
        assertTrue(done)
    }

    @Test
    fun signin_in_progress_button_is_labelled_and_disabled() {
        setContent { SignInSlide(loggedIn = false, username = "", signingIn = true, onSignIn = {}, onLater = {}) }

        // The spinner-only button still carries an accessible name and is disabled while in flight.
        composeTestRule.onNodeWithContentDescription(sem.signingIn).assertIsNotEnabled()
    }

    // --- Page indicator -----------------------------------------------------------------------------

    @Test
    fun page_indicator_announces_step_position_as_one_node() {
        setContent { PageIndicator(pageCount = 7, currentPage = 2) }

        composeTestRule.onNodeWithContentDescription(sem.stepThreeOfSeven).assertIsDisplayed()
    }

    // --- Region picker ------------------------------------------------------------------------------

    @Test
    fun region_picker_rows_are_radio_buttons_and_select() {
        var selected: Country? = null
        setContent {
            OnboardingRegionPicker(
                countries = persistentListOf(us, gb),
                selectedId = us.id,
                onSelect = { selected = it },
                onDismiss = {},
            )
        }

        // Each country row announces as a radio button (the a11y role), one per supported country.
        composeTestRule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            .assertCountEquals(2)

        composeTestRule.onNodeWithText(gb.name).performClick()
        assertTrue(selected == gb)
    }

    @Test
    fun region_picker_stays_open_when_its_list_is_dragged() {
        var dismissed = false
        setContent {
            OnboardingRegionPicker(
                countries = persistentListOf(us, gb),
                selectedId = us.id,
                onSelect = {},
                onDismiss = { dismissed = true },
            )
        }

        // The list can't scroll; these drags used to pull the whole sheet down and close it on release.
        val row = composeTestRule.onNodeWithText(gb.name)
        row.performTouchInput { swipeUp(startY = centerY, endY = centerY - 400f, durationMillis = 600) }
        row.performTouchInput { swipeDown(startY = centerY, endY = centerY + 400f, durationMillis = 600) }
        composeTestRule.waitForIdle()

        assertTrue(!dismissed)
        composeTestRule.onNodeWithText(gb.name).assertIsDisplayed()
    }

    private fun setContent(content: @Composable () -> Unit) {
        composeTestRule.setContent {
            sem = Semantics.load()
            GameDealsTheme { content() }
        }
    }

    private data class Semantics(
        val alertsOn: String,
        val turnOn: String,
        val notifDecline: String,
        val off: String,
        val denied: String,
        val openSettings: String,
        val signInAction: String,
        val signedInAsBob: String,
        val signingIn: String,
        val done: String,
        val stepThreeOfSeven: String,
    ) {
        companion object {
            @Composable
            fun load(): Semantics = Semantics(
                alertsOn = stringResource(Res.string.onboarding_notifications_enabled),
                turnOn = stringResource(Res.string.onboarding_notifications_enable),
                notifDecline = stringResource(Res.string.onboarding_notifications_decline),
                off = stringResource(Res.string.onboarding_notifications_off),
                denied = stringResource(Res.string.onboarding_notifications_denied),
                openSettings = stringResource(Res.string.onboarding_open_settings),
                signInAction = stringResource(Res.string.onboarding_signin_action),
                signedInAsBob = stringResource(Res.string.onboarding_signin_signed_in_as, "bob"),
                signingIn = stringResource(Res.string.onboarding_signing_in),
                done = stringResource(Res.string.onboarding_done),
                stepThreeOfSeven = stringResource(Res.string.onboarding_page_indicator, 3, 7),
            )
        }
    }
}
