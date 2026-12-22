package dev.vmikk.eventtracker.ui.settings

import android.Manifest
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Icon
import android.provider.Settings
import android.text.format.DateFormat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.vmikk.eventtracker.R
import dev.vmikk.eventtracker.domain.model.ThemeMode
import dev.vmikk.eventtracker.tile.QuickLogTileService
import dev.vmikk.eventtracker.tile.QuickTileComponent
import dev.vmikk.eventtracker.ui.components.EmojiRain
import dev.vmikk.eventtracker.ui.components.RainItem
import dev.vmikk.eventtracker.ui.components.rememberReduceMotion
import dev.vmikk.eventtracker.ui.theme.TrackerTheme
import java.time.DayOfWeek
import java.time.LocalTime
import kotlinx.coroutines.launch

/** Settings tab: appearance, calendar, tracking, reminders, security, data and about. */
@Composable
fun SettingsScreen(
    onManageEventTypes: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenExport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var notificationsGranted by remember { mutableStateOf(hasNotificationPermission(context)) }
    LifecycleResumeEffect(Unit) {
        notificationsGranted = hasNotificationPermission(context)
        viewModel.refreshAppLockAvailability()
        onPauseOrDispose {}
    }
    val notificationLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            notificationsGranted = granted
            viewModel.onReminderToggled(enabled = true, permissionGranted = granted)
        }
    val actions = SettingsActions(
        onThemeModeSelected = viewModel::onThemeModeSelected,
        onDynamicColorChanged = viewModel::onDynamicColorChanged,
        onWeekStartSelected = viewModel::onWeekStartSelected,
        onMaxMarkersChanged = viewModel::onMaxMarkersChanged,
        onManageEventTypes = onManageEventTypes,
        onTileTypeSelected = viewModel::onTileTypeSelected,
        onAddTile = {
            requestAddTile(context) { messageRes ->
                scope.launch { snackbarHostState.showSnackbar(resources.getString(messageRes)) }
            }
        },
        onReminderToggled = { enabled ->
            if (enabled && !hasNotificationPermission(context)) {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                viewModel.onReminderToggled(enabled, permissionGranted = true)
            }
        },
        onReminderTimeChanged = viewModel::onReminderTimeChanged,
        onOpenNotificationSettings = { openNotificationSettings(context) },
        onAppLockToggled = viewModel::onAppLockToggled,
        onOpenBackup = onOpenBackup,
        onOpenExport = onOpenExport,
        onVersionTap = viewModel::onVersionTap,
    )
    Box(modifier) {
        SettingsContent(
            state = state,
            notificationsGranted = notificationsGranted,
            actions = actions,
            snackbarHostState = snackbarHostState,
        )
        if (state.versionEggActive) {
            VersionEgg(
                types = state.activeTypes,
                onStart = {
                    scope.launch { snackbarHostState.showSnackbar(resources.getString(R.string.settings_version_egg)) }
                },
                onFinished = viewModel::onVersionEggFinished,
            )
        }
    }
}

/** The version easter egg: a snackbar ([onStart]) and the user's own event types raining over the screen. */
@Composable
private fun VersionEgg(types: List<TileTypeUi>, onStart: () -> Unit, onFinished: () -> Unit) {
    val showRain = !rememberReduceMotion() && types.isNotEmpty()
    LaunchedEffect(Unit) {
        onStart()
        if (!showRain) onFinished()
    }
    // Leaving the screen ends the egg, so it does not replay on return.
    DisposableEffect(Unit) { onDispose(onFinished) }
    if (showRain) {
        EmojiRain(items = remember(types) { types.map { RainItem(it.emoji, it.color) } }, onFinished = onFinished)
    }
}

private fun hasNotificationPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED

private fun openNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

/** Asks the system to add the Quick Settings tile; [onResult] gets the snackbar text for the outcome. */
private fun requestAddTile(context: Context, onResult: (Int) -> Unit) {
    // Only offered once a type is chosen; enable here too so the request never races TileSync.
    QuickTileComponent.setEnabled(context, true)
    val manager = context.getSystemService(StatusBarManager::class.java)
    if (manager == null) {
        onResult(R.string.settings_tile_not_added)
        return
    }
    manager.requestAddTileService(
        ComponentName(context, QuickLogTileService::class.java),
        context.getString(R.string.tile_label),
        Icon.createWithResource(context, R.drawable.ic_tile_quick_log),
        ContextCompat.getMainExecutor(context),
    ) { code ->
        onResult(
            when (code) {
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.settings_tile_added
                StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.settings_tile_already_added
                else -> R.string.settings_tile_not_added
            },
        )
    }
}

/** Stateless settings list; dialogs are owned here, side effects are delegated to [actions]. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    notificationsGranted: Boolean,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val context = LocalContext.current
    val locale = LocalConfiguration.current.locales[0]
    var dialog by rememberSaveable { mutableStateOf<SettingsDialog?>(null) }
    Scaffold(
        modifier = modifier,
        topBar = { TopAppBar(title = { Text(stringResource(R.string.nav_settings)) }) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        LazyColumn(contentPadding = padding) {
            trackingSection(state, actions) { dialog = it }
            calendarSection(state, locale, actions) { dialog = it }
            appearanceSection(state, actions)
            remindersSection(state, notificationsGranted, actions) { dialog = it }
            securitySection(state, actions)
            dataSection(actions)
            aboutSection(actions.onVersionTap)
        }
    }
    when (dialog) {
        SettingsDialog.WEEK_START -> WeekStartDialog(
            selected = state.weekStart,
            locale = locale,
            onSelected = {
                actions.onWeekStartSelected(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )

        SettingsDialog.TILE_TYPE -> TileTypeDialog(
            selectedId = state.tileType?.id,
            types = state.activeTypes,
            onSelected = { id ->
                actions.onTileTypeSelected(id)
                dialog = if (id == null) null else SettingsDialog.ADD_TILE
            },
            onDismiss = { dialog = null },
        )

        SettingsDialog.ADD_TILE -> AddTileDialog(
            onAdd = {
                actions.onAddTile()
                dialog = null
            },
            onDismiss = { dialog = null },
        )

        SettingsDialog.REMINDER_TIME -> ReminderTimeDialog(
            initial = state.reminderTime ?: DEFAULT_REMINDER_TIME,
            is24Hour = DateFormat.is24HourFormat(context),
            onConfirm = {
                actions.onReminderTimeChanged(it)
                dialog = null
            },
            onDismiss = { dialog = null },
        )

        null -> Unit
    }
}

private val previewState = SettingsUiState(
    isLoading = false,
    themeMode = ThemeMode.DARK,
    dynamicColor = false,
    weekStart = DayOfWeek.MONDAY,
    maxMarkersPerCell = 3,
    reminderTime = LocalTime.of(20, 0),
    tileType = TileTypeUi("a", "Workout", "🏋️", 0xFF43A047.toInt()),
    activeTypes = listOf(TileTypeUi("a", "Workout", "🏋️", 0xFF43A047.toInt())),
    appLockEnabled = false,
    appLockAvailable = false,
)

@PreviewLightDark
@Composable
private fun SettingsContentPreview() {
    TrackerTheme(dynamicColor = false) {
        SettingsContent(state = previewState, notificationsGranted = false, actions = SettingsActions())
    }
}
