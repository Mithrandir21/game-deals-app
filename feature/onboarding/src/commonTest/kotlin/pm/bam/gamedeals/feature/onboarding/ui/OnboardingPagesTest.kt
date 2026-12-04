package pm.bam.gamedeals.feature.onboarding.ui

import pm.bam.gamedeals.feature.onboarding.ui.OnboardingPage.Devices
import pm.bam.gamedeals.feature.onboarding.ui.OnboardingPage.Notifications
import pm.bam.gamedeals.feature.onboarding.ui.OnboardingPage.Region
import pm.bam.gamedeals.feature.onboarding.ui.OnboardingPage.SignIn
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class OnboardingPagesTest {

    @Test
    fun without_the_device_feature_the_carousel_keeps_its_seven_pages() {
        val pages = onboardingPages(withDevices = false)
        assertEquals(7, pages.size)
        assertFalse(Devices in pages)
        assertEquals(5, pages.indexOf(Notifications), "the notifications step stays where existing tests expect it")
        assertEquals(SignIn, pages.last())
    }

    @Test
    fun with_it_where_do_you_play_follows_the_region_step() {
        val pages = onboardingPages(withDevices = true)
        assertEquals(8, pages.size)
        assertEquals(pages.indexOf(Region) + 1, pages.indexOf(Devices))
        assertEquals(pages.indexOf(Devices) + 1, pages.indexOf(Notifications))
        assertEquals(SignIn, pages.last())
    }
}
