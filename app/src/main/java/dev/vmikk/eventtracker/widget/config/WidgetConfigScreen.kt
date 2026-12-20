package dev.vmikk.eventtracker.widget.config

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * SKELETON (T5.8 fills it in): the widget's type choice — "Automatic" (first types in your order) or a checklist of
 * active types; Save persists via `WidgetConfigRepository.setTypeIds` and then calls [onSaved]; close/Back → [onCancel].
 */
@Composable
fun WidgetConfigScreen(onSaved: () -> Unit, onCancel: () -> Unit, modifier: Modifier = Modifier) {
    @Suppress("UNUSED_VARIABLE")
    val unused = Triple(onSaved, onCancel, modifier)
}
