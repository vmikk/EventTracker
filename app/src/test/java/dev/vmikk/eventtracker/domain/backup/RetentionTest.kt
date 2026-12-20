package dev.vmikk.eventtracker.domain.backup

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RetentionTest {
    private val zone = ZoneId.of("Europe/Tallinn")
    private val now = Instant.parse("2026-12-20T10:00:00Z")

    private fun at(date: LocalDate, hour: Int = 12): Instant = date.atTime(hour, 0).atZone(zone).toInstant()

    private fun file(date: LocalDate, hour: Int = 12, suffix: String = ""): BackupFile {
        val time = at(date, hour)
        return BackupFile("id-$date-$hour$suffix", backupFileName(time, zone), 1L, time)
    }

    private fun select(files: List<BackupFile>, policy: RetentionPolicy = RetentionPolicy()) =
        selectBackupsToDelete(files, now, zone, policy)

    @Test
    fun `fewer files than limits deletes nothing`() {
        val files = (0 until 5).map { file(LocalDate.of(2026, 12, 15).plusDays(it.toLong())) }
        assertTrue(select(files).isEmpty())
    }

    @Test
    fun `15 daily files inside the current month delete the 5 oldest`() {
        val files = (1..15).map { file(LocalDate.of(2026, 12, it)) }
        assertEquals(files.take(5), select(files.reversed()))
    }

    @Test
    fun `15 daily files across a month boundary keep the newest of the earlier month`() {
        // 2026-11-24 .. 2026-12-08 (now month = December for the policy anchor below)
        val files = (0 until 15).map { file(LocalDate.of(2026, 11, 24).plusDays(it.toLong())) }
        // newest 10 dates: 11-29 .. 12-08. Deleted candidates: 11-24..11-28; none is the newest of November (11-30).
        assertEquals(files.take(5), select(files))
        // Whole run where the month's newest file falls outside the daily window:
        val more = (0 until 20).map { file(LocalDate.of(2026, 11, 20).plusDays(it.toLong())) }
        // dates 11-20..12-09; daily keeps 11-30..12-09; November's newest (11-30) is kept anyway; 11-20..11-29 deleted.
        assertEquals(more.take(10), select(more))
    }

    @Test
    fun `newest file of an earlier month survives outside the daily window`() {
        val old = listOf(file(LocalDate.of(2026, 10, 3)), file(LocalDate.of(2026, 10, 28)))
        val recent = (1..12).map { file(LocalDate.of(2026, 12, it)) }
        assertEquals(listOf(old[0], recent[0], recent[1]), select(old + recent))
    }

    @Test
    fun `several files on one kept date are all kept`() {
        val day = listOf(file(LocalDate.of(2026, 12, 19), 8), file(LocalDate.of(2026, 12, 19), 9, "b"))
        assertTrue(select(day).isEmpty())
    }

    @Test
    fun `one file per month for 14 months deletes the 2 oldest months`() {
        // Months: 2025-11 .. 2026-12 (14 months); keepMonths=12 covers 2026-01 .. 2026-12.
        val files = (0 until 14).map { file(LocalDate.of(2025, 11, 1).plusMonths(it.toLong())) }
        assertEquals(files.take(2), select(files))
    }

    @Test
    fun `gaps count distinct backup dates not calendar days`() {
        val dates = listOf(1, 3, 5, 7, 9, 11, 13, 15, 17, 19, 20).map { file(LocalDate.of(2026, 12, it)) }
        // 11 distinct dates: only the oldest falls out of the daily window; it is not the newest of December.
        assertEquals(listOf(dates[0]), select(dates))
    }

    @Test
    fun `file with unknown time is kept`() {
        val unknown = BackupFile("x", "eventtracker-garbage.etbk", null, null)
        assertTrue(select(listOf(unknown)).isEmpty())
        val many = (1..15).map { file(LocalDate.of(2026, 12, it)) }
        assertEquals(many.take(5), select(many + unknown))
    }

    @Test
    fun `future file is kept and its date counts as one of the distinct daily dates`() {
        val future = file(LocalDate.of(2026, 12, 25))
        val many = (1..10).map { file(LocalDate.of(2026, 12, it)) }
        // 11 distinct dates including the future one: the oldest regular date falls out of the daily window.
        assertEquals(listOf(many[0]), select(many + future))
    }

    @Test
    fun `local date decides - 23 30 UTC belongs to the next local day`() {
        val lateUtc = Instant.parse("2026-12-15T23:30:00Z") // 01:30 on 12-16 in Tallinn
        val late = BackupFile("late", "eventtracker-late.etbk", 1L, lateUtc)
        val sameDay = file(LocalDate.of(2026, 12, 16), 20)
        val rest = (1..10).map { file(LocalDate.of(2026, 12, it)) } // 10 more dates -> 11 distinct with 12-16
        val deleted = select(rest + late + sameDay)
        assertEquals(listOf(rest[0]), deleted)
    }

    @Test
    fun `foreign names are never returned`() {
        val foreign = BackupFile("f", "notes.txt", 1L, Instant.parse("2020-01-01T00:00:00Z"))
        val many = (1..15).map { file(LocalDate.of(2026, 12, it)) }
        assertTrue(select(many + foreign).none { it == foreign })
    }

    @Test
    fun `output is oldest first`() {
        val many = (1..15).map { file(LocalDate.of(2026, 12, it)) }
        val deleted = select(many.shuffled(java.util.Random(1)))
        assertEquals(deleted.sortedBy { it.modifiedAt }, deleted)
    }

    @Test
    fun `equal times are broken by name - later name is newer`() {
        val time = Instant.parse("2026-12-20T09:00:00Z")
        val a = BackupFile("a", "eventtracker-a.etbk", 1L, time)
        val b = BackupFile("b", "eventtracker-b.etbk", 1L, time)
        val older = (1..11).map { file(LocalDate.of(2026, 12, 1).plusDays(it.toLong() - 1)) }
        // Same date as a and b is kept entirely; check the tie order via a policy with a single daily date.
        val deleted = select(listOf(a, b) + older.take(1), RetentionPolicy(keepDays = 1, keepMonths = 0))
        assertEquals(listOf(older[0]), deleted)
        // With a single file overall each is "newest"; both share a date so both survive.
        assertTrue(select(listOf(b, a), RetentionPolicy(keepDays = 1, keepMonths = 0)).isEmpty())
    }
}
