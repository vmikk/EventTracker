package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenu
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.ValueKind
import dev.vmikk.eventtracker.ui.theme.TrackerTheme

/** Create/edit form for one event type. Calls [onDone] after a successful save or on back. */
@Composable
fun EventTypeEditScreen(
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventTypeEditViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val currentOnDone by rememberUpdatedState(onDone)
    LaunchedEffect(state.saved) {
        if (state.saved) currentOnDone()
    }
    EventTypeEditContent(
        state = state,
        onBack = onDone,
        onNameChange = viewModel::onNameChange,
        onEmojiChange = viewModel::onEmojiChange,
        onColorChange = viewModel::onColorChange,
        onCategoryChange = viewModel::onCategoryChange,
        onCreateCategory = viewModel::onCreateCategory,
        onValueKindChange = viewModel::onValueKindChange,
        onValueUnitChange = viewModel::onValueUnitChange,
        onSave = viewModel::onSave,
        modifier = modifier,
    )
}

@Composable
fun EventTypeEditContent(
    state: EventTypeEditUiState,
    onBack: () -> Unit,
    onNameChange: (String) -> Unit,
    onEmojiChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onCreateCategory: (String) -> Unit,
    onValueKindChange: (ValueKind) -> Unit,
    onValueUnitChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(
                            if (state.isNew) R.string.types_edit_title_new else R.string.types_edit_title_edit,
                        ),
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = !state.isLoading && !state.isSaving) {
                        Text(stringResource(R.string.types_save))
                    }
                },
            )
        },
    ) { padding ->
        if (state.isLoading) {
            Box(Modifier.padding(padding).fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            EditorForm(
                state = state,
                onNameChange = onNameChange,
                onEmojiChange = onEmojiChange,
                onColorChange = onColorChange,
                onCategoryChange = onCategoryChange,
                onCreateCategory = onCreateCategory,
                onValueKindChange = onValueKindChange,
                onValueUnitChange = onValueUnitChange,
                onSave = onSave,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@Composable
private fun EditorForm(
    state: EventTypeEditUiState,
    onNameChange: (String) -> Unit,
    onEmojiChange: (String) -> Unit,
    onColorChange: (Int) -> Unit,
    onCategoryChange: (String?) -> Unit,
    onCreateCategory: (String) -> Unit,
    onValueKindChange: (ValueKind) -> Unit,
    onValueUnitChange: (String) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showCustomColor by rememberSaveable { mutableStateOf(false) }
    var showNewCategory by rememberSaveable { mutableStateOf(false) }
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        OutlinedTextField(
            value = state.name,
            onValueChange = onNameChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.types_name_label)) },
            isError = state.nameError != null,
            supportingText = state.nameError?.let { error -> { Text(stringResource(nameErrorText(error))) } },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
        )
        OutlinedTextField(
            value = state.emoji,
            onValueChange = onEmojiChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.types_emoji_label)) },
            supportingText = { Text(stringResource(R.string.types_emoji_supporting)) },
            singleLine = true,
            shape = MaterialTheme.shapes.large,
        )
        Section(stringResource(R.string.types_color_label)) {
            ColorPicker(
                selected = state.color,
                onSelected = onColorChange,
                onCustomClick = { showCustomColor = true },
            )
        }
        CategoryDropdown(
            state = state,
            onCategoryChange = onCategoryChange,
            onNewCategory = { showNewCategory = true },
        )
        Section(stringResource(R.string.types_value_kind_label)) {
            ValueKindSelector(selected = state.valueKind, onSelected = onValueKindChange)
            when (state.valueKind) {
                ValueKind.NUMBER -> OutlinedTextField(
                    value = state.valueUnit,
                    onValueChange = onValueUnitChange,
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text(stringResource(R.string.types_unit_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onSave() }),
                    shape = MaterialTheme.shapes.large,
                )

                ValueKind.DURATION -> Text(
                    text = stringResource(R.string.types_kind_duration_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )

                ValueKind.NONE -> Unit
            }
        }
    }
    if (showCustomColor) {
        CustomColorDialog(
            initial = state.color,
            onConfirm = {
                onColorChange(it)
                showCustomColor = false
            },
            onDismiss = { showCustomColor = false },
        )
    }
    if (showNewCategory) {
        NewCategoryDialog(
            onConfirm = {
                onCreateCategory(it)
                showNewCategory = false
            },
            onDismiss = { showNewCategory = false },
        )
    }
}

private fun nameErrorText(error: NameError): Int = when (error) {
    NameError.BLANK -> R.string.types_name_error_blank
    NameError.TAKEN -> R.string.types_name_error_taken
}

@Composable
private fun Section(title: String, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryDropdown(
    state: EventTypeEditUiState,
    onCategoryChange: (String?) -> Unit,
    onNewCategory: () -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedName = state.categories.firstOrNull { it.id == state.categoryId }?.name
        ?: stringResource(R.string.types_category_none)
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedName,
            onValueChange = {},
            readOnly = true,
            modifier = Modifier
                .fillMaxWidth()
                .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
            label = { Text(stringResource(R.string.types_category_label)) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expanded) },
            shape = MaterialTheme.shapes.large,
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.types_category_none)) },
                onClick = {
                    expanded = false
                    onCategoryChange(null)
                },
            )
            state.categories.forEach { category ->
                DropdownMenuItem(
                    text = { Text(category.name) },
                    onClick = {
                        expanded = false
                        onCategoryChange(category.id)
                    },
                )
            }
            DropdownMenuItem(
                text = { Text(stringResource(R.string.types_category_new)) },
                onClick = {
                    expanded = false
                    onNewCategory()
                },
            )
        }
    }
}

@Composable
private fun ValueKindSelector(selected: ValueKind, onSelected: (ValueKind) -> Unit) {
    val kinds = ValueKind.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        kinds.forEachIndexed { index, kind ->
            SegmentedButton(
                selected = kind == selected,
                onClick = { onSelected(kind) },
                shape = SegmentedButtonDefaults.itemShape(index, kinds.size),
            ) {
                Text(
                    stringResource(
                        when (kind) {
                            ValueKind.NONE -> R.string.types_kind_none
                            ValueKind.NUMBER -> R.string.types_kind_number
                            ValueKind.DURATION -> R.string.types_kind_duration
                        },
                    ),
                )
            }
        }
    }
}

@Composable
private fun PreviewHost(state: EventTypeEditUiState) {
    TrackerTheme(dynamicColor = false) {
        Surface {
            EventTypeEditContent(
                state = state,
                onBack = {},
                onNameChange = {},
                onEmojiChange = {},
                onColorChange = {},
                onCategoryChange = {},
                onCreateCategory = {},
                onValueKindChange = {},
                onValueUnitChange = {},
                onSave = {},
            )
        }
    }
}

private val previewCategories = listOf(CategoryOptionUi("c1", "Fitness"), CategoryOptionUi("c2", "Wellbeing"))

@PreviewLightDark
@Composable
private fun EditLoadingPreview() = PreviewHost(EventTypeEditUiState(isLoading = true))

@PreviewLightDark
@Composable
private fun EditNewPreview() = PreviewHost(
    EventTypeEditUiState(isLoading = false, color = 0xFF1E88E5.toInt(), categories = previewCategories),
)

@PreviewLightDark
@Composable
private fun EditExistingPreview() = PreviewHost(
    EventTypeEditUiState(
        isLoading = false,
        isNew = false,
        name = "Running",
        emoji = "🏃",
        color = 0xFF123456.toInt(),
        categoryId = "c1",
        categories = previewCategories,
        valueKind = ValueKind.NUMBER,
        valueUnit = "km",
    ),
)

@PreviewLightDark
@Composable
private fun EditErrorPreview() = PreviewHost(
    EventTypeEditUiState(
        isLoading = false,
        name = "Running",
        color = 0xFF43A047.toInt(),
        valueKind = ValueKind.DURATION,
        nameError = NameError.TAKEN,
    ),
)
