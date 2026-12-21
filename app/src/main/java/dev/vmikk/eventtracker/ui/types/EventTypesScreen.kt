package dev.vmikk.eventtracker.ui.types

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Event-type management list: reorder, archive, delete; tap a row to edit. */
@Composable
fun EventTypesScreen(
    onBack: () -> Unit,
    onAddType: () -> Unit,
    onEditType: (String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: EventTypesViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    EventTypesContent(
        state = state,
        onBack = onBack,
        onAddType = onAddType,
        onEditType = onEditType,
        onMove = viewModel::onMove,
        onMoveFinished = viewModel::onMoveFinished,
        onArchive = viewModel::onArchive,
        onUnarchive = viewModel::onUnarchive,
        onRequestDelete = viewModel::onRequestDelete,
        onConfirmDelete = viewModel::onConfirmDelete,
        onDismissDelete = viewModel::onDismissDelete,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier,
    )
}

/** Stateless content of the event-types list screen. */
@Composable
fun EventTypesContent(
    state: EventTypesUiState,
    onBack: () -> Unit,
    onAddType: () -> Unit,
    onEditType: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onMoveFinished: () -> Unit,
    onArchive: (String) -> Unit,
    onUnarchive: (String) -> Unit,
    onRequestDelete: (String) -> Unit,
    onConfirmDelete: () -> Unit,
    onDismissDelete: () -> Unit,
    onMessageShown: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    val messageText = state.message?.let { messageText(it) }
    LaunchedEffect(messageText) {
        if (messageText != null) {
            snackbarHostState.showSnackbar(messageText)
            onMessageShown()
        }
    }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.event_types_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            val addLabel = stringResource(R.string.types_add)
            ExtendedFloatingActionButton(
                onClick = onAddType,
                modifier = Modifier.semantics { contentDescription = addLabel },
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.types_add)) },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        when {
            state.isLoading -> LoadingContent(Modifier.padding(padding))

            state.active.isEmpty() && state.archived.isEmpty() -> EmptyContent(Modifier.padding(padding))

            else -> TypesList(
                state = state,
                contentPadding = padding,
                onEditType = onEditType,
                onMove = onMove,
                onMoveFinished = onMoveFinished,
                onArchive = onArchive,
                onUnarchive = onUnarchive,
                onRequestDelete = onRequestDelete,
            )
        }
    }
    state.pendingDelete?.let { pending ->
        DeleteTypeDialog(pending = pending, onConfirm = onConfirmDelete, onDismiss = onDismissDelete)
    }
}

@Composable
private fun messageText(message: EventTypesMessage): String = when (message) {
    is EventTypesMessage.UnarchiveNameTaken -> stringResource(R.string.types_unarchive_name_taken, message.name)
}

@Composable
private fun TypesList(
    state: EventTypesUiState,
    contentPadding: PaddingValues,
    onEditType: (String) -> Unit,
    onMove: (Int, Int) -> Unit,
    onMoveFinished: () -> Unit,
    onArchive: (String) -> Unit,
    onUnarchive: (String) -> Unit,
    onRequestDelete: (String) -> Unit,
) {
    val listState = rememberLazyListState()
    // Active rows start at list index 0, so list indices equal indices into `state.active`.
    val reorderState = rememberReorderableLazyListState(listState) { from, to -> onMove(from.index, to.index) }
    var archivedExpanded by rememberSaveable { mutableStateOf(false) }
    val lastActive = state.active.lastIndex
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding() + FAB_CLEARANCE,
        ),
    ) {
        itemsIndexed(state.active, key = { _, row -> row.type.id }) { index, row ->
            ReorderableItem(reorderState, key = row.type.id) {
                EventTypeRow(
                    row = row,
                    onClick = { onEditType(row.type.id) },
                    onArchiveToggle = { onArchive(row.type.id) },
                    onDelete = { onRequestDelete(row.type.id) },
                    dragHandle = {
                        DragHandleIcon(
                            typeName = row.type.name,
                            modifier = Modifier.draggableHandle(onDragStopped = onMoveFinished),
                        )
                    },
                    onMoveUp = if (index > 0) {
                        {
                            onMove(index, index - 1)
                            onMoveFinished()
                        }
                    } else {
                        null
                    },
                    onMoveDown = if (index < lastActive) {
                        {
                            onMove(index, index + 1)
                            onMoveFinished()
                        }
                    } else {
                        null
                    },
                )
            }
        }
        if (state.archived.isNotEmpty()) {
            item(key = ARCHIVED_HEADER_KEY) {
                ArchivedHeader(
                    count = state.archived.size,
                    expanded = archivedExpanded,
                    onToggle = { archivedExpanded = !archivedExpanded },
                )
            }
            if (archivedExpanded) {
                items(state.archived, key = { it.type.id }) { row ->
                    EventTypeRow(
                        row = row,
                        onClick = { onEditType(row.type.id) },
                        onArchiveToggle = { onUnarchive(row.type.id) },
                        onDelete = { onRequestDelete(row.type.id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ArchivedHeader(count: Int, expanded: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier) {
    ListItem(
        onClick = onToggle,
        modifier = modifier,
        trailingContent = {
            Icon(
                imageVector = if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = stringResource(
                    if (expanded) R.string.types_archived_collapse else R.string.types_archived_expand,
                ),
            )
        },
    ) {
        Text(
            text = stringResource(R.string.types_archived_section, count),
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun LoadingContent(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.types_loading)
    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyContent(modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = Icons.Outlined.Category,
            contentDescription = null,
            modifier = Modifier.padding(bottom = 16.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(
            text = stringResource(R.string.types_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.types_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp),
        )
    }
}

private val FAB_CLEARANCE = 88.dp
private const val ARCHIVED_HEADER_KEY = "archived-header"

private fun previewState(
    isLoading: Boolean = false,
    withArchived: Boolean = true,
    pendingDelete: PendingDeleteUi? = null,
) = EventTypesUiState(
    isLoading = isLoading,
    active = listOf(
        EventTypeRowUi(previewType("1", "Running", "🏃"), "Fitness"),
        EventTypeRowUi(previewType("2", "Reading", "📚"), null),
        EventTypeRowUi(previewType("3", "Meditation"), "Wellbeing"),
    ),
    archived = if (withArchived) {
        listOf(EventTypeRowUi(previewType("4", "Swimming", "🏊", archived = true), "Fitness"))
    } else {
        emptyList()
    },
    pendingDelete = pendingDelete,
)

@Composable
private fun PreviewHost(state: EventTypesUiState) {
    TrackerTheme(dynamicColor = false) {
        Surface {
            EventTypesContent(
                state = state,
                onBack = {},
                onAddType = {},
                onEditType = {},
                onMove = { _, _ -> },
                onMoveFinished = {},
                onArchive = {},
                onUnarchive = {},
                onRequestDelete = {},
                onConfirmDelete = {},
                onDismissDelete = {},
                onMessageShown = {},
            )
        }
    }
}

@PreviewLightDark
@Composable
private fun EventTypesLoadingPreview() = PreviewHost(EventTypesUiState(isLoading = true))

@PreviewLightDark
@Composable
private fun EventTypesEmptyPreview() = PreviewHost(EventTypesUiState(isLoading = false))

@PreviewLightDark
@Composable
private fun EventTypesPopulatedPreview() = PreviewHost(previewState())

@PreviewLightDark
@Composable
private fun EventTypesDeleteDialogPreview() = PreviewHost(
    previewState(pendingDelete = PendingDeleteUi(previewType("1", "Running", "🏃"), entryCount = 12)),
)
