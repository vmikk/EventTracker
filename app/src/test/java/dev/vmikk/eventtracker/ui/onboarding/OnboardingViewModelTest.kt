package dev.vmikk.eventtracker.ui.onboarding

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.testing.FakeSettingsRepository
import dev.vmikk.eventtracker.testing.MainDispatcherRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test

class OnboardingViewModelTest {
    @get:Rule
    val mainRule = MainDispatcherRule()

    private val settings = FakeSettingsRepository()
    private val vm = OnboardingViewModel(settings)

    @Test
    fun `finish persists onboardingDone then exposes result`() = runTest {
        assertNull(vm.finished.value)
        vm.finish(openBackup = true)
        assertEquals(true, settings.settings.first().onboardingDone)
        assertEquals(OnboardingFinish(openBackup = true), vm.finished.value)
    }

    @Test
    fun `second finish is ignored`() = runTest {
        vm.finish(openBackup = true)
        vm.finish(openBackup = false)
        assertEquals(OnboardingFinish(openBackup = true), vm.finished.value)
    }

    @Test
    fun `skip finishes without backup`() = runTest {
        vm.skip()
        assertEquals(true, settings.settings.first().onboardingDone)
        assertEquals(OnboardingFinish(openBackup = false), vm.finished.value)
    }

    @Test
    fun `demo chip cycles unset happened not happened unset`() {
        val demo = DemoChipState()
        assertNull(demo.state)
        assertEquals(EntryState.HAPPENED, demo.advance())
        assertEquals(EntryState.NOT_HAPPENED, demo.advance())
        assertNull(demo.advance())
        assertNull(demo.state)
    }
}
