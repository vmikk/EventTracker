package dev.vmikk.eventtracker.ui.stats

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Insights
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

/** Stats screen. Placeholder until M2. */
@Composable
fun StatsScreen(modifier: Modifier = Modifier) {
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_stats)) }) },
    ) { padding ->
        PlaceholderContent(
            message = stringResource(R.string.placeholder_stats),
            icon = Icons.Outlined.Insights,
            modifier = Modifier.padding(padding),
        )
    }
}

@PreviewLightDark
@Composable
private fun StatsScreenPreview() {
    TrackerTheme(dynamicColor = false) { StatsScreen() }
}
