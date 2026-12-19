package dev.vmikk.eventtracker.ui.day

import dev.vmikk.eventtracker.domain.model.EventProperty
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.PropertyOption
import dev.vmikk.eventtracker.domain.model.PropertyValue

/** Why a field cannot be submitted. */
enum class FieldError { INVALID_NUMBER, INVALID_DURATION }

/**
 * Raw input of one property. Which members are used depends on `property.kind`: [text] for NUMBER, DURATION and TEXT,
 * [flag] for BOOLEAN (null = unanswered), [selected] option ids for the choice kinds.
 */
data class PropertyField(
    val property: EventProperty,
    val text: String = "",
    val flag: Boolean? = null,
    val selected: Set<String> = emptySet(),
) {
    val error: FieldError?
        get() = when (property.kind) {
            PropertyKind.NUMBER -> if (isValidDecimalInput(text)) null else FieldError.INVALID_NUMBER

            PropertyKind.DURATION -> if (text.isBlank() ||
                parseDurationMinutes(text) != null
            ) {
                null
            } else {
                FieldError.INVALID_DURATION
            }

            else -> null
        }

    /** Duration entered so far, for display next to the field. */
    val parsedMinutes: Int? get() = if (property.kind == PropertyKind.DURATION) parseDurationMinutes(text) else null

    /** Options to offer: non-archived ones, plus archived ones that are currently selected. */
    val visibleOptions: List<PropertyOption>
        get() = property.options
            .filter { !it.archived || it.id in selected }
            .sortedBy { it.sortOrder }

    /** Value to store, or null when the field is blank/unselected or invalid. */
    fun toValue(): PropertyValue? = when (property.kind) {
        PropertyKind.NUMBER -> parseDecimal(text)?.let { PropertyValue.Number(it) }

        PropertyKind.DURATION -> parseDurationMinutes(text)?.let { PropertyValue.Duration(it) }

        PropertyKind.BOOLEAN -> flag?.let { PropertyValue.Bool(it) }

        PropertyKind.TEXT -> text.trim().takeIf { it.isNotEmpty() }?.let { PropertyValue.Text(it) }

        PropertyKind.SINGLE_CHOICE, PropertyKind.MULTI_CHOICE -> {
            val known = property.options.map { it.id }.toSet()
            selected.filter { it in known }.toSet().takeIf { it.isNotEmpty() }?.let { PropertyValue.Choice(it) }
        }
    }
}

/** In-progress input for a list of properties (normally `type.activeProperties`). Immutable; updates return copies. */
data class PropertyForm(val fields: List<PropertyField>) {
    val isValid: Boolean get() = fields.all { it.error == null }

    /** Submittable values by property id; blank/unselected fields are absent. Invalid fields are absent too. */
    fun toValues(): Map<String, PropertyValue> =
        fields.mapNotNull { field -> field.toValue()?.let { field.property.id to it } }.toMap()

    fun withText(propertyId: String, text: String): PropertyForm = update(propertyId) { it.copy(text = text) }

    /** Sets a BOOLEAN answer; passing the current answer again clears it. */
    fun toggleFlag(propertyId: String, flag: Boolean): PropertyForm =
        update(propertyId) { it.copy(flag = if (it.flag == flag) null else flag) }

    /** Selects/deselects an option: SINGLE_CHOICE keeps at most one (re-selecting clears), MULTI_CHOICE toggles. */
    fun toggleOption(propertyId: String, optionId: String): PropertyForm = update(propertyId) { field ->
        val next = when {
            optionId in field.selected -> field.selected - optionId
            field.property.kind == PropertyKind.SINGLE_CHOICE -> setOf(optionId)
            else -> field.selected + optionId
        }
        field.copy(selected = next)
    }

    private fun update(propertyId: String, transform: (PropertyField) -> PropertyField) =
        copy(fields = fields.map { if (it.property.id == propertyId) transform(it) else it })

    companion object {
        /** Builds a form for [properties] (sorted by `sortOrder`), prefilled from [values]. */
        fun create(properties: List<EventProperty>, values: Map<String, PropertyValue>): PropertyForm = PropertyForm(
            properties.sortedBy { it.sortOrder }.map { property ->
                val value = values[property.id]
                when {
                    property.kind == PropertyKind.NUMBER && value is PropertyValue.Number ->
                        PropertyField(property, text = formatForInput(value.value))

                    property.kind == PropertyKind.DURATION && value is PropertyValue.Duration ->
                        PropertyField(property, text = formatDurationForInput(value.minutes))

                    property.kind == PropertyKind.TEXT && value is PropertyValue.Text ->
                        PropertyField(property, text = value.value)

                    property.kind == PropertyKind.BOOLEAN && value is PropertyValue.Bool ->
                        PropertyField(property, flag = value.value)

                    property.kind.isChoice && value is PropertyValue.Choice ->
                        PropertyField(property, selected = value.optionIds)

                    else -> PropertyField(property)
                }
            },
        )
    }
}
