package dev.vmikk.eventtracker.ui.calendar

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.components.PlaceholderContent
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Home screen. Placeholder until M1 (month pager, markers, day sheet). */
@Composable
fun CalendarScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_calendar)) }) },
    ) { padding ->
        PlaceholderContent(
            message = stringResource(R.string.placeholder_calendar),
            modifier = Modifier.padding(padding),
        )
    }
}

@PreviewLightDark
@Composable
private fun CalendarScreenPreview() {
    TrackerTheme(dynamicColor = false) { CalendarScreen() }
}
