package dev.vmikk.eventtracker.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation-Compose routes. */
@Serializable
data object CalendarRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

/** Event-type management; reachable from Settings and from the day sheet. */
@Serializable
data object EventTypesRoute
