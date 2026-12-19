package dev.vmikk.eventtracker.testing

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/** Fixed clock at noon UTC of [date]. */
fun fixedClock(date: LocalDate = LocalDate.of(2026, 12, 17)): Clock =
    Clock.fixed(date.atTime(12, 0).toInstant(ZoneOffset.UTC), ZoneId.of("UTC"))

/** Clock whose instant can be moved in tests (e.g. to cross midnight). */
class MutableClock(var instant: Instant, private val zone: ZoneId = ZoneId.of("UTC")) : Clock() {
    override fun getZone(): ZoneId = zone
    override fun withZone(zone: ZoneId): Clock = MutableClock(instant, zone)
    override fun instant(): Instant = instant
}
