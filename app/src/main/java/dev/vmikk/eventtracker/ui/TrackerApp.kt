package dev.vmikk.eventtracker.ui

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import dev.vmikk.eventtracker.ui.components.rememberWindowLayout
import dev.vmikk.eventtracker.ui.navigation.TopLevelDestination
import dev.vmikk.eventtracker.ui.navigation.TrackerNavHost

/**
 * Root composable: top-level navigation + nav host. The navigation bar is shown only on top-level destinations:
 * a bottom [NavigationBar] on compact windows, a [NavigationRail] on the start edge from medium width up
 * ([WindowLayout.useNavigationRail]). Each screen owns its own top app bar and window-inset handling for the top edge.
 */
@Composable
fun TrackerApp(
    startWithOnboarding: Boolean,
    modifier: Modifier = Modifier,
    navController: NavHostController = rememberNavController(),
) {
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showNavigation = currentDestination == null ||
        TopLevelDestination.entries.any { currentDestination.isOn(it) }
    val useRail = rememberWindowLayout().useNavigationRail
    val onNavigate: (TopLevelDestination) -> Unit = { navController.navigateToTopLevel(it) }

    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        bottomBar = {
            if (showNavigation && !useRail) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.isOn(destination) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { onNavigate(destination) },
                            icon = { DestinationIcon(destination, selected) },
                            label = { Text(stringResource(destination.label)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        Row(
            Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            val railShown = showNavigation && useRail
            if (railShown) {
                NavigationRail(
                    windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                ) {
                    Spacer(Modifier.weight(1f))
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination?.isOn(destination) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { onNavigate(destination) },
                            icon = { DestinationIcon(destination, selected) },
                            label = { Text(stringResource(destination.label)) },
                        )
                    }
                    Spacer(Modifier.weight(1f))
                }
            }
            TrackerNavHost(
                navController = navController,
                startWithOnboarding = startWithOnboarding,
                // The rail already pads for the start-edge system bars / cutout; screens must not pad again.
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (railShown) {
                            Modifier.consumeWindowInsets(
                                WindowInsets.safeDrawing.only(WindowInsetsSides.Start),
                            )
                        } else {
                            Modifier
                        },
                    ),
            )
        }
    }
}

@Composable
private fun DestinationIcon(destination: TopLevelDestination, selected: Boolean) {
    val icon = if (selected) destination.selectedIcon else destination.unselectedIcon
    Icon(imageVector = icon, contentDescription = null)
}

private fun NavDestination.isOn(destination: TopLevelDestination): Boolean =
    hierarchy.any { it.hasRoute(destination.routeClass) }

private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
