package dev.vmikk.eventtracker.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navDeepLink
import dev.vmikk.eventtracker.ui.backup.BackupScreen
import dev.vmikk.eventtracker.ui.calendar.CalendarScreen
import dev.vmikk.eventtracker.ui.export.ExportScreen
import dev.vmikk.eventtracker.ui.settings.SettingsScreen
import dev.vmikk.eventtracker.ui.stats.StatsScreen
import dev.vmikk.eventtracker.ui.stats.TypeStatsScreen
import dev.vmikk.eventtracker.ui.types.EventTypeEditScreen
import dev.vmikk.eventtracker.ui.types.EventTypesScreen

@Composable
fun TrackerNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
        navController = navController,
        startDestination = CalendarRoute,
        modifier = modifier,
    ) {
        composable<CalendarRoute> {
            CalendarScreen(
                onManageEventTypes = { navController.navigate(EventTypesRoute) },
            )
        }
        composable<StatsRoute> {
            StatsScreen(
                onOpenType = { typeId, period ->
                    navController.navigate(
                        TypeStatsRoute(
                            typeId = typeId,
                            periodKind = period.kind.name,
                            startEpochDay = period.start.toEpochDay(),
                            endEpochDay = period.end.toEpochDay(),
                        ),
                    )
                },
            )
        }
        composable<TypeStatsRoute> {
            // The ViewModel reads its args from SavedStateHandle (`savedStateHandle.toRoute<TypeStatsRoute>()`).
            TypeStatsScreen(onBack = { navController.popBackStack() })
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onManageEventTypes = { navController.navigate(EventTypesRoute) },
                onOpenBackup = { navController.navigate(BackupRoute) },
                onOpenExport = { navController.navigate(ExportRoute) },
            )
        }
        composable<BackupRoute>(deepLinks = listOf(navDeepLink<BackupRoute>(basePath = BACKUP_DEEP_LINK))) {
            BackupScreen(onBack = { navController.popBackStack() })
        }
        composable<ExportRoute> { ExportScreen(onBack = { navController.popBackStack() }) }
        composable<EventTypesRoute> {
            EventTypesScreen(
                onBack = { navController.popBackStack() },
                onAddType = { navController.navigate(EventTypeEditRoute()) },
                onEditType = { id -> navController.navigate(EventTypeEditRoute(typeId = id)) },
            )
        }
        composable<EventTypeEditRoute> {
            // The ViewModel reads `typeId` from SavedStateHandle (`savedStateHandle.toRoute<EventTypeEditRoute>()`).
            EventTypeEditScreen(onDone = { navController.popBackStack() })
        }
    }
}
