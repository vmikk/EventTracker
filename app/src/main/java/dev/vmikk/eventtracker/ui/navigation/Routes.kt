package dev.vmikk.eventtracker.ui.navigation

import kotlinx.serialization.Serializable

/** Type-safe Navigation-Compose routes. */
@Serializable
data object CalendarRoute

@Serializable
data object StatsRoute

@Serializable
data object SettingsRoute

/** Event-type management list; reachable from Settings and from the day sheet. */
@Serializable
data object EventTypesRoute

/** Create (`typeId == null`) or edit an event type. */
@Serializable
data class EventTypeEditRoute(val typeId: String? = null)
