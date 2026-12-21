package dev.vmikk.eventtracker.tile

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.quicklog.QuickType

/** Which subtitle string the tile shows (resolved to text by the service). */
enum class TileSubtitle { CHOOSE_TYPE, HAPPENED, UNSET, NOT_HAPPENED }

/**
 * Pure description of the tile. [label] is `null` for the default "Quick log" label (no usable type).
 * [active] = tile is ACTIVE (today's state is HAPPENED), otherwise INACTIVE.
 */
data class TileModel(val active: Boolean, val label: String?, val subtitle: TileSubtitle)

/** Maps the chosen type (`null` = none chosen, missing or archived) to what the tile shows. */
fun tileModelFor(quick: QuickType?): TileModel {
    if (quick == null) return TileModel(active = false, label = null, subtitle = TileSubtitle.CHOOSE_TYPE)
    val type = quick.type
    return TileModel(
        active = quick.state == EntryState.HAPPENED,
        label = listOfNotNull(type.emoji?.takeIf { it.isNotBlank() }, type.name).joinToString(" "),
        subtitle = when (quick.state) {
            EntryState.HAPPENED -> TileSubtitle.HAPPENED
            EntryState.NOT_HAPPENED -> TileSubtitle.NOT_HAPPENED
            null -> TileSubtitle.UNSET
        },
    )
}

/** What a tap on the tile does. */
sealed interface TileClickAction {
    /** No usable type chosen: open the app on Settings. */
    data object OpenSettings : TileClickAction

    /** Toggle happened ↔ unset for [typeId]. */
    data class Toggle(val typeId: String) : TileClickAction
}

/** Tile click action: open settings when no type is chosen, otherwise toggle that type. */
fun tileClickAction(quick: QuickType?): TileClickAction =
    if (quick == null) TileClickAction.OpenSettings else TileClickAction.Toggle(quick.type.id)
