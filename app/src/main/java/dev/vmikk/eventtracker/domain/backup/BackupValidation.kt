package dev.vmikk.eventtracker.domain.backup

import dev.vmikk.eventtracker.domain.model.EntryState
import dev.vmikk.eventtracker.domain.model.PropertyKind
import dev.vmikk.eventtracker.domain.model.ThemeMode
import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Structural validation of a parsed document, before anything is written. Returns null when valid, otherwise the
 * problem ([BackupProblem.NOT_A_BACKUP], [BackupProblem.NEWER_FORMAT] or [BackupProblem.INVALID_CONTENT]) and a short
 * English diagnostic (for logs/tests; the UI shows a localized message per problem).
 *
 * Checks: format == [BACKUP_FORMAT]; 1 ≤ schemaVersion ≤ [BACKUP_SCHEMA_VERSION]; ids unique per collection
 * (categories, types, properties, options); non-blank type/property names and option labels; known PropertyKind /
 * EntryState names; parseable ISO dates; count ≥ 1; entries reference a type of the document; categoryId (if set)
 * references a category of the document; no duplicate (date, eventTypeId); values only on HAPPENED entries;
 * value.propertyId belongs to the entry's type; optionIds belong to that property; settings enum names known
 * (unknown/invalid settings fields are an error too).
 *
 * Not checked here (dropped and counted at write time instead): a value whose payload does not match the kind.
 *
 * Beyond the list above (they would otherwise fail on a primary-key conflict while writing): property and option ids
 * must be unique across the whole document (they are global primary keys) and custom entry ids must be unique.
 */
fun validateBackup(document: BackupDocument): Pair<BackupProblem, String>? {
    if (document.format != BACKUP_FORMAT) {
        return BackupProblem.NOT_A_BACKUP to "format is '${document.format}', expected '$BACKUP_FORMAT'"
    }
    if (document.schemaVersion > BACKUP_SCHEMA_VERSION) {
        return BackupProblem.NEWER_FORMAT to
            "schemaVersion ${document.schemaVersion} is newer than $BACKUP_SCHEMA_VERSION"
    }
    val problem = firstContentProblem(document)
    return problem?.let { BackupProblem.INVALID_CONTENT to it }
}

private fun firstContentProblem(document: BackupDocument): String? {
    if (document.schemaVersion < 1) return "schemaVersion ${document.schemaVersion} is invalid"

    val categoryIds = HashSet<String>()
    document.categories.forEachIndexed { i, c ->
        if (!categoryIds.add(c.id)) return "categories[$i]: duplicate id ${c.id}"
    }

    val typeIds = HashSet<String>()
    val propertyIds = HashSet<String>()
    val optionIds = HashSet<String>()
    // type id -> property id -> (kind, option ids)
    val propertiesByType = HashMap<String, Map<String, Pair<PropertyKind, Set<String>>>>()
    document.eventTypes.forEachIndexed { ti, t ->
        val at = "eventTypes[$ti]"
        if (!typeIds.add(t.id)) return "$at: duplicate id ${t.id}"
        if (t.name.isBlank()) return "$at: blank name"
        if (t.categoryId != null && t.categoryId !in categoryIds) {
            return "$at: unknown categoryId ${t.categoryId}"
        }
        val props = HashMap<String, Pair<PropertyKind, Set<String>>>()
        t.properties.forEachIndexed { pi, p ->
            val ap = "$at.properties[$pi]"
            if (!propertyIds.add(p.id)) return "$ap: duplicate id ${p.id}"
            if (p.name.isBlank()) return "$ap: blank name"
            val kind = PropertyKind.entries.firstOrNull { it.name == p.kind }
                ?: return "$ap: unknown kind ${p.kind}"
            val own = HashSet<String>()
            p.options.forEachIndexed { oi, o ->
                val ao = "$ap.options[$oi]"
                if (!optionIds.add(o.id)) return "$ao: duplicate id ${o.id}"
                if (o.label.isBlank()) return "$ao: blank label"
                own += o.id
            }
            props[p.id] = kind to own
        }
        propertiesByType[t.id] = props
    }

    val seen = HashSet<Pair<String, String>>()
    document.dayEntries.forEachIndexed { i, e ->
        val at = "dayEntries[$i]"
        val state = EntryState.entries.firstOrNull { it.name == e.state } ?: return "$at: unknown state ${e.state}"
        parseDate(e.date) ?: return "$at: invalid date ${e.date}"
        if (e.count < 1) return "$at: count ${e.count} < 1"
        val props = propertiesByType[e.eventTypeId] ?: return "$at: unknown eventTypeId ${e.eventTypeId}"
        if (!seen.add(e.date to e.eventTypeId)) return "$at: duplicate entry for ${e.date} / ${e.eventTypeId}"
        if (state != EntryState.HAPPENED && e.values.isNotEmpty()) return "$at: values on a $state entry"
        e.values.forEachIndexed { vi, v ->
            val av = "$at.values[$vi]"
            val (_, options) = props[v.propertyId] ?: return "$av: unknown propertyId ${v.propertyId}"
            v.optionIds?.firstOrNull {
                it !in options
            }?.let { return "$av: option $it does not belong to ${v.propertyId}" }
        }
    }

    val customIds = HashSet<String>()
    document.customEntries.forEachIndexed { i, c ->
        val at = "customEntries[$i]"
        if (!customIds.add(c.id)) return "$at: duplicate id ${c.id}"
        parseDate(c.date) ?: return "$at: invalid date ${c.date}"
    }

    return document.settings?.let(::settingsProblem)
}

private val timeFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

private fun settingsProblem(s: BackupSettings): String? {
    if (s.themeMode != null && ThemeMode.entries.none { it.name == s.themeMode }) {
        return "settings: unknown themeMode ${s.themeMode}"
    }
    if (s.weekStart != null && s.weekStart !in 1..7) return "settings: weekStart ${s.weekStart} not in 1..7"
    if (s.reminderTime != null) {
        val ok = try {
            LocalTime.parse(s.reminderTime, timeFormat)
            true
        } catch (_: DateTimeException) {
            false
        }
        if (!ok) return "settings: invalid reminderTime ${s.reminderTime}"
    }
    return null
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (_: DateTimeException) {
    null
}
