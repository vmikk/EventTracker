package dev.vmikk.eventtracker.screenshots

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.v2.createComposeRule
import dev.vmikk.eventtracker.ui.onboarding.OnboardingContent
import dev.vmikk.eventtracker.ui.onboarding.OnboardingPage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the four onboarding pages and of the full screen (page 1 with Skip / Next). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class OnboardingScreenshotTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun onboarding_page_1() = shoot("onboarding_page_1") { OnboardingPage(0) }

    @Test
    fun onboarding_page_2() = shoot("onboarding_page_2") { OnboardingPage(1) }

    @Test
    fun onboarding_page_3() = shoot("onboarding_page_3") { OnboardingPage(2) }

    @Test
    fun onboarding_page_4() = shoot("onboarding_page_4") { OnboardingPage(3) }

    @Test
    fun onboarding_screen() = shoot("onboarding_screen") {
        OnboardingContent(onSkip = {}, onFinish = {}, modifier = Modifier.fillMaxSize())
    }
}
