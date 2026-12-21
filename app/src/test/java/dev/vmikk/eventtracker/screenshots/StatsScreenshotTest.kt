package dev.vmikk.eventtracker.screenshots

import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.vmikk.eventtracker.ui.stats.StatsCard
import dev.vmikk.eventtracker.ui.stats.StatsPreviewData
import dev.vmikk.eventtracker.ui.stats.TypeStatsActions
import dev.vmikk.eventtracker.ui.stats.TypeStatsContent
import dev.vmikk.eventtracker.ui.stats.previewState
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Screenshots of the stats screens: an overview card (with chart) and the per-type detail content. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi")
class StatsScreenshotTest {
    @Test
    fun stats_overview_card() = shoot("stats_overview_card") {
        StatsCard(StatsPreviewData.cards.first(), onClick = {}, modifier = Modifier.padding(16.dp))
    }

    @Test
    fun stats_type_detail() = shoot("stats_type_detail") {
        TypeStatsContent(previewState(withData = true), TypeStatsActions())
    }
}
