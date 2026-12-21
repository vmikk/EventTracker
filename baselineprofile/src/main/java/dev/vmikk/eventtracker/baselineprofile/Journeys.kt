package dev.vmikk.eventtracker.baselineprofile

import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Direction
import androidx.test.uiautomator.Until

/** Package of the app under test (no applicationIdSuffix in any build type). */
const val TARGET_PACKAGE = "dev.vmikk.eventtracker"

private const val WAIT_MS = 5_000L

/**
 * Leaves onboarding if it is shown (fresh install) by tapping "Skip", then waits for the calendar.
 * Texts are the app's English strings: run the journeys on an English-locale device.
 */
fun MacrobenchmarkScope.skipOnboardingIfShown() {
    device.wait(Until.hasObject(By.text("Skip").pkg(TARGET_PACKAGE)), WAIT_MS)
    device.findObject(By.text("Skip"))?.click()
    device.wait(Until.hasObject(By.desc("Open today")), WAIT_MS)
}

/** The hot path of daily use: swipe months, open today's day sheet, toggle a chip, then visit Stats and Settings. */
fun MacrobenchmarkScope.dailyUseJourney() {
    val width = device.displayWidth
    val height = device.displayHeight
    // Month pager: swipe back and forth on the grid area.
    repeat(2) {
        device.swipe(width * 3 / 4, height / 3, width / 4, height / 3, SWIPE_STEPS)
        device.waitForIdle()
    }
    repeat(2) {
        device.swipe(width / 4, height / 3, width * 3 / 4, height / 3, SWIPE_STEPS)
        device.waitForIdle()
    }

    // Today's day sheet: cycle the seeded "Workout" chip through all three states, then close the sheet.
    device.findObject(By.desc("Open today"))?.click()
    device.wait(Until.hasObject(By.descStartsWith("Workout")), WAIT_MS)
    repeat(CHIP_STATES) {
        device.findObject(By.descStartsWith("Workout"))?.click()
        device.waitForIdle()
    }
    device.pressBack()
    device.waitForIdle()

    device.findObject(By.text("Stats"))?.click()
    device.waitForIdle()
    device.findObject(By.scrollable(true))?.scroll(Direction.DOWN, 1f)
    device.waitForIdle()

    device.findObject(By.text("Settings"))?.click()
    device.waitForIdle()
    device.findObject(By.text("Calendar"))?.click()
    device.waitForIdle()
}

private const val SWIPE_STEPS = 20
private const val CHIP_STATES = 3
