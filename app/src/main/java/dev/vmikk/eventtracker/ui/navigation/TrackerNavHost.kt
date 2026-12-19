package dev.vmikk.eventtracker.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import dev.vmikk.eventtracker.ui.calendar.CalendarScreen
import dev.vmikk.eventtracker.ui.settings.SettingsScreen
import dev.vmikk.eventtracker.ui.stats.StatsScreen
import dev.vmikk.eventtracker.ui.types.EventTypesScreen

@Composable
fun TrackerNavHost(navController: NavHostController, modifier: Modifier = Modifier) {
    NavHost(
        navController = navController,
        startDestination = CalendarRoute,
        modifier = modifier,
    ) {
        composable<CalendarRoute> {
            CalendarScreen()
        }
        composable<StatsRoute> {
            StatsScreen()
        }
        composable<SettingsRoute> {
            SettingsScreen(
                onManageEventTypes = { navController.navigate(EventTypesRoute) },
            )
        }
        composable<EventTypesRoute> {
            EventTypesScreen(onBack = { navController.popBackStack() })
        }
    }
}
