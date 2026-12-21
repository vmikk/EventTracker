package dev.vmikk.eventtracker.ui.onboarding

import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.EventType
import dev.vmikk.eventtracker.domain.model.EventTypePalette
import dev.vmikk.eventtracker.ui.day.DayChip
import dev.vmikk.eventtracker.ui.day.DayChipUi
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import kotlinx.coroutines.launch

private const val PAGE_COUNT = 4
private const val LAST_PAGE = PAGE_COUNT - 1

/**
 * First-launch onboarding (brief §6.7, T5.1): 4 skippable pages. Finishing or skipping sets
 * `onboardingDone` (in its ViewModel) and then calls [onDone]; `openBackup = true` when the user chose to set up
 * backup on the last page (the caller then opens the Backup screen above the calendar).
 */
@Composable
fun OnboardingScreen(
    onDone: (openBackup: Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val finished by viewModel.finished.collectAsState()
    val latestOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(finished) {
        finished?.let { latestOnDone(it.openBackup) }
    }
    OnboardingContent(
        onSkip = viewModel::skip,
        onFinish = viewModel::finish,
        modifier = modifier,
    )
}

/** Stateless content of the onboarding screen. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun OnboardingContent(
    onSkip: () -> Unit,
    onFinish: (openBackup: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    val page = pagerState.currentPage

    fun goTo(target: Int) {
        scope.launch {
            if (reduceMotion) pagerState.scrollToPage(target) else pagerState.animateScrollToPage(target)
        }
    }

    BackHandler(enabled = page > 0) { goTo(page - 1) }

    Surface(modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            HorizontalPager(state = pagerState, modifier = Modifier.weight(1f)) { index ->
                OnboardingPage(index)
            }
            PageIndicator(
                current = page,
                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 12.dp),
            )
            if (page < LAST_PAGE) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onSkip) { Text(stringResource(R.string.onboarding_skip)) }
                    Button(onClick = { goTo(page + 1) }) { Text(stringResource(R.string.onboarding_next)) }
                }
            } else {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Button(onClick = { onFinish(true) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.onboarding_backup_setup))
                    }
                    OutlinedButton(onClick = { onFinish(false) }, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.onboarding_backup_not_now))
                    }
                }
            }
        }
    }
}

/** True when the user turned system animations off ("remove animations"): page changes then jump. */
@Composable
private fun rememberReduceMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember(resolver) {
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    }
}

/** One onboarding page (emoji, title + body, illustration); [index] is 0-based. */
@Composable
internal fun OnboardingPage(index: Int) {
    when (index) {
        0 -> PageScaffold(
            R.string.onboarding_track_emoji,
            R.string.onboarding_track_title,
            R.string.onboarding_track_body,
        ) {
            SampleTypesIllustration()
        }

        1 -> PageScaffold(R.string.onboarding_tap_emoji, R.string.onboarding_tap_title, R.string.onboarding_tap_body) {
            DemoChip()
        }

        2 -> PageScaffold(
            R.string.onboarding_skipped_emoji,
            R.string.onboarding_skipped_title,
            R.string.onboarding_skipped_body,
        ) { StatesIllustration() }

        else -> PageScaffold(
            R.string.onboarding_backup_emoji,
            R.string.onboarding_backup_title,
            R.string.onboarding_backup_body,
        ) {}
    }
}

@Composable
private fun PageScaffold(emojiRes: Int, titleRes: Int, bodyRes: Int, illustration: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(
            text = stringResource(emojiRes),
            fontSize = 96.sp,
            modifier = Modifier.clearAndSetSemantics {},
        )
        // Title + body are one TalkBack node ("title, body"); the illustration below stays separately focusable.
        Column(
            modifier = Modifier.semantics(mergeDescendants = true) {},
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                text = stringResource(titleRes),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                text = stringResource(bodyRes),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
        illustration()
    }
}

@Composable
private fun SampleTypesIllustration() {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        val types = sampleTypes()
        types.forEach { type ->
            DayChip(DayChipUi(type, EntryState.HAPPENED), onClick = {}, onLongClick = {})
        }
    }
}

@Composable
private fun DemoChip() {
    val demo = remember { DemoChipState() }
    var state by remember { mutableStateOf(demo.state) }
    val type = sampleTypes().first()
    DayChip(
        chip = DayChipUi(type, state),
        onClick = { state = demo.advance() },
        onLongClick = {},
    )
}

@Composable
private fun StatesIllustration() {
    val type = sampleTypes().first()
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        listOf(null, EntryState.HAPPENED, EntryState.NOT_HAPPENED).forEach { state ->
            DayChip(DayChipUi(type, state), onClick = {}, onLongClick = {})
        }
    }
}

@Composable
private fun sampleTypes(): List<EventType> {
    val names = listOf(
        stringResource(R.string.onboarding_sample_workout) to "🏋️",
        stringResource(R.string.onboarding_sample_study) to "📚",
        stringResource(R.string.onboarding_sample_coffee) to "☕",
    )
    return remember(names) {
        names.mapIndexed { i, (name, emoji) ->
            EventType(
                id = "onboarding-$i",
                name = name,
                emoji = emoji,
                color = EventTypePalette.colorFor(i * 4 + 1),
                categoryId = null,
                sortOrder = i,
                archived = false,
                createdAt = 0,
                updatedAt = 0,
            )
        }
    }
}

@Composable
private fun PageIndicator(current: Int, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.onboarding_page_indicator, current + 1, PAGE_COUNT)
    Row(
        modifier.clearAndSetSemantics {
            contentDescription = description
            liveRegion = LiveRegionMode.Polite
        },
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(PAGE_COUNT) { i ->
            val selected = i == current
            val color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(Modifier.size(if (selected) 12.dp else 8.dp).background(color, CircleShape))
        }
    }
}

@PreviewLightDark
@Composable
private fun Page1Preview() = PreviewPage(0)

@PreviewLightDark
@Composable
private fun Page2Preview() = PreviewPage(1)

@PreviewLightDark
@Composable
private fun Page3Preview() = PreviewPage(2)

@PreviewLightDark
@Composable
private fun Page4Preview() = PreviewPage(3)

@Composable
private fun PreviewPage(index: Int) {
    TrackerTheme(dynamicColor = false) { Surface { OnboardingPage(index) } }
}

@PreviewLightDark
@Composable
private fun ScreenFontScale2Preview() {
    TrackerTheme(dynamicColor = false) {
        androidx.compose.runtime.CompositionLocalProvider(
            LocalDensity provides Density(LocalDensity.current.density, fontScale = 2f),
        ) { OnboardingContent(onSkip = {}, onFinish = {}) }
    }
}
