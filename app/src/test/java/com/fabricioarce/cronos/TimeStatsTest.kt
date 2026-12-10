package com.fabricioarce.cronos

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TimeStatsTest {
    private val utc = ZoneId.of("UTC")
    private fun instant(value: String) = Instant.parse(value).toEpochMilli()
    private fun date(value: String) = LocalDate.parse(value)
    private fun session(start: String, end: String?, id: String = start) =
        Session(id, "a", instant(start), end?.let(::instant))

    @Test fun splitsMidnightAndClipsCurrentTimer() {
        val stats = TimeStats(utc, instant("2026-03-02T00:45:00Z"))
        val sessions = listOf(
            session("2026-03-01T23:00:00Z", "2026-03-02T00:15:00Z"),
            session("2026-03-02T00:15:00Z", null),
        )
        val range = DateRange(date("2026-03-01"), date("2026-03-03"))
        assertEquals(mapOf(date("2026-03-01") to 3_600_000L, date("2026-03-02") to 2_700_000L),
            stats.byDay(sessions, range).dayTotals())
        assertEquals(mapOf("a" to 2_700_000L),
            stats.byDay(sessions, DateRange(date("2026-03-02"), date("2026-03-03"))).byActivity())
    }

    @Test fun usesActualElapsedHoursOnDaylightSavingChange() {
        val zone = ZoneId.of("America/New_York")
        val stats = TimeStats(zone, instant("2026-03-10T00:00:00Z"))
        val sessions = listOf(session("2026-03-08T05:00:00Z", "2026-03-09T04:00:00Z"))
        assertEquals(23 * 3_600_000L,
            stats.byDay(sessions, DateRange(date("2026-03-08"), date("2026-03-09"))).values.sum())
        val hours = stats.byHour(sessions, date("2026-03-08"))
        assertEquals(23, hours.size)
        assertEquals(3, hours[2].hour)
        assertEquals(23 * 3_600_000L, hours.sumOf { it.millis })
        assertEquals(0L, stats.byHour(emptyList(), date("2026-03-08")).sumOf { it.millis })
    }

    @Test fun supportsConfiguredWeekBoundaryAndPeriodChange() {
        val anchor = date("2026-03-01")
        assertEquals(DateRange(date("2026-02-23"), date("2026-03-02")), Period.WEEK.range(anchor, DayOfWeek.MONDAY))
        assertEquals(DateRange(anchor, date("2026-03-08")), Period.WEEK.range(anchor, DayOfWeek.SUNDAY))
        assertEquals(50.0, TimeStats.changePercent(150, 100)!!, 0.001)
        assertEquals(-100.0, TimeStats.changePercent(0, 100)!!, 0.001)
        assertEquals(0.0, TimeStats.changePercent(0, 0)!!, 0.001)
        assertNull(TimeStats.changePercent(1, 0))
    }

    @Test fun streakKeepsYesterdayWhileTodayIsInProgressAndStopsAtGap() {
        val stats = TimeStats(utc, instant("2026-03-05T01:00:00Z"))
        val sessions = listOf(
            session("2026-03-01T00:00:00Z", "2026-03-01T01:00:00Z"),
            session("2026-03-03T00:00:00Z", "2026-03-03T01:00:00Z"),
            session("2026-03-04T00:00:00Z", "2026-03-04T01:00:00Z"),
            session("2026-03-05T00:30:00Z", null),
        )
        assertEquals(2, stats.streak(sessions, "a", 60))
        assertEquals(3, stats.streak(sessions, "a", 30))
        assertEquals(0, stats.streak(sessions, "other", 30))
        assertEquals(emptyMap<LocalDate, Long>(), stats.byDay(emptyList(), Period.DAY.range(stats.today, DayOfWeek.MONDAY)).dayTotals())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsEmptyPeriod() {
        DateRange(date("2026-03-01"), date("2026-03-01"))
    }
}
