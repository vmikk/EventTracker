package dev.vmikk.eventtracker.ui.stats

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.stats.PeriodKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

@StringRes
private fun PeriodKind.labelRes(): Int = when (this) {
    PeriodKind.WEEK -> R.string.stats_kind_week
    PeriodKind.MONTH -> R.string.stats_kind_month
    PeriodKind.YEAR -> R.string.stats_kind_year
    PeriodKind.CUSTOM -> R.string.stats_kind_custom
}

/** Week / Month / Year / Custom switch. Every kind (also the selected one) reports through [onKindClick]. */
@Composable
fun PeriodKindSelector(selected: PeriodKind, onKindClick: (PeriodKind) -> Unit, modifier: Modifier = Modifier) {
    val description = stringResource(R.string.stats_kind_selector_description)
    val kinds = PeriodKind.entries
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth().semantics { contentDescription = description }) {
        kinds.forEachIndexed { index, kind ->
            SegmentedButton(
                selected = kind == selected,
                onClick = { onKindClick(kind) },
                shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
            ) {
                Text(stringResource(kind.labelRes()))
            }
        }
    }
}

@PreviewLightDark
@Composable
private fun PeriodKindSelectorPreview() {
    TrackerTheme(dynamicColor = false) {
        Surface { PeriodKindSelector(selected = PeriodKind.MONTH, onKindClick = {}) }
    }
}
