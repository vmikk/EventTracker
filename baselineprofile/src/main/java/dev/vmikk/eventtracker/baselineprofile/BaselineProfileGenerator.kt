package dev.vmikk.eventtracker.baselineprofile

import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Generates the baseline profile (and the startup profile used for DEX layout) from a cold start followed by
 * [dailyUseJourney]. Run with `./gradlew :app:generateReleaseBaselineProfile` on a connected API 33+ device.
 */
@RunWith(AndroidJUnit4::class)
class BaselineProfileGenerator {
    @get:Rule
    val rule = BaselineProfileRule()

    @Test
    fun generate() = rule.collect(packageName = TARGET_PACKAGE, includeInStartupProfile = true) {
        pressHome()
        startActivityAndWait()
        skipOnboardingIfShown()
        dailyUseJourney()
    }
}
