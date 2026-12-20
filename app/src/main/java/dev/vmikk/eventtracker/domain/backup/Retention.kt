package dev.vmikk.eventtracker.domain.backup

import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/** How many backups a destination keeps (brief §7.2: last 10 daily + 1 per month for the last 12 months). */
data class RetentionPolicy(val keepDays: Int = 10, val keepMonths: Int = 12) {
    init {
        require(keepDays >= 1 && keepMonths >= 0)
    }
}

/**
 * Backup files the [policy] no longer needs, oldest first. Pure; the caller deletes them.
 *
 * Dates are local dates in [zone] of [BackupFile.madeAt]. A file is KEPT when any rule keeps it:
 * 1. **Daily:** it was made on one of the [RetentionPolicy.keepDays] most recent distinct dates that have backups.
 *    ALL files of such a date are kept (several manual/safety backups on one day all survive — a safety backup made
 *    before a REPLACE restore must not be pruned by the next night's run).
 * 2. **Monthly:** it is the newest file of its calendar month, for the [RetentionPolicy.keepMonths] months ending
 *    with the month of [now] (inclusive). Older months keep nothing by this rule.
 * 3. **Safety:** its time is unknown (`madeAt == null`), or it is the newest file overall, or its time is after [now]
 *    (clock skew).
 * Only names passing [isBackupFileName] are considered; other files are never returned. Ties in time are broken by
 * name (later name = newer).
 */
fun selectBackupsToDelete(
    files: List<BackupFile>,
    now: Instant,
    zone: ZoneId,
    policy: RetentionPolicy = RetentionPolicy(),
): List<BackupFile> {
    val order = compareBy<Pair<BackupFile, Instant>>({ it.second }, { it.first.name })
    val candidates = files.filter { isBackupFileName(it.name) }
    val known = candidates.mapNotNull { file -> file.madeAt(zone)?.let { file to it } }.sortedWith(order)
    if (known.isEmpty()) return emptyList()

    val keepDates = known.map { it.second.atZone(zone).toLocalDate() }.distinct().takeLast(policy.keepDays).toSet()
    val nowMonth = YearMonth.from(now.atZone(zone))
    val oldestMonth = nowMonth.minusMonths(policy.keepMonths.toLong() - 1)
    val keepIds = mutableSetOf<BackupFile>()
    known.groupBy { YearMonth.from(it.second.atZone(zone)) }.forEach { (month, inMonth) ->
        if (month >= oldestMonth && month <= nowMonth) keepIds += inMonth.last().first
    }
    keepIds += known.last().first
    return known.filter { (file, time) ->
        time <= now && file !in keepIds && time.atZone(zone).toLocalDate() !in keepDates
    }.map { it.first }
}
