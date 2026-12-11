package com.fabricioarce.cronos

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters.previousOrSame

enum class Period(val label: String) {
    DAY("Día"), WEEK("Semana"), MONTH("Mes"), YEAR("Año");

    fun move(date: LocalDate, steps: Long): LocalDate = when (this) {
        DAY -> date.plusDays(steps)
        WEEK -> date.plusWeeks(steps)
        MONTH -> date.plusMonths(steps)
        YEAR -> date.plusYears(steps)
    }

    fun range(date: LocalDate, weekStart: DayOfWeek): DateRange {
        val start = when (this) {
            DAY -> date
            WEEK -> date.with(previousOrSame(weekStart))
            MONTH -> date.withDayOfMonth(1)
            YEAR -> date.withDayOfYear(1)
        }
        return DateRange(start, move(start, 1))
    }
}

data class DateRange(val start: LocalDate, val endExclusive: LocalDate) {
    init { require(start < endExclusive) }
    val days: Long get() = ChronoUnit.DAYS.between(start, endExclusive)
}

data class DayActivity(val date: LocalDate, val activityId: String)
data class HourTotal(val hour: Int, val millis: Long)

fun Session.pausedMillis(
    pauses: List<SessionPause>, now: Long, from: Long = startTime, to: Long = endTime ?: now,
): Long {
    val start = maxOf(startTime, from)
    val end = minOf(endTime ?: now, to)
    return pauses.sumOf { pause ->
        (minOf(end, pause.endTime ?: now) - maxOf(start, pause.startTime)).coerceAtLeast(0)
    }
}

fun Session.activeMillis(
    pauses: List<SessionPause>, now: Long, from: Long = startTime, to: Long = endTime ?: now,
): Long {
    val gross = (minOf(endTime ?: now, to) - maxOf(startTime, from)).coerceAtLeast(0)
    return gross - pausedMillis(pauses, now, from, to)
}

fun SessionPause.clippedTo(start: Long, end: Long): SessionPause? {
    val clippedStart = maxOf(startTime, start)
    val clippedEnd = minOf(endTime ?: end, end)
    return if (clippedEnd > clippedStart) copy(startTime = clippedStart, endTime = clippedEnd) else null
}

class TimeStats(
    private val zone: ZoneId,
    private val now: Long,
    private val pausesBySession: Map<String, List<SessionPause>> = emptyMap(),
) {
    val today: LocalDate get() = localDate(now)

    fun localDate(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(zone).toLocalDate()
    private fun boundary(date: LocalDate): Long = date.atStartOfDay(zone).toInstant().toEpochMilli()

    fun byDay(sessions: List<Session>, range: DateRange): Map<DayActivity, Long> {
        val start = boundary(range.start)
        val end = boundary(range.endExclusive)
        val result = mutableMapOf<DayActivity, Long>()
        for (session in sessions) {
            var cursor = maxOf(start, session.startTime)
            val stop = minOf(end, session.endTime ?: now)
            while (cursor < stop) {
                val date = localDate(cursor)
                val next = minOf(stop, boundary(date.plusDays(1)))
                val key = DayActivity(date, session.activityId)
                val active = session.activeMillis(pausesBySession[session.id].orEmpty(), now, cursor, next)
                if (active > 0) result[key] = result.getOrDefault(key, 0) + active
                cursor = next
            }
        }
        return result
    }

    fun byHour(sessions: List<Session>, date: LocalDate): List<HourTotal> {
        val end = boundary(date.plusDays(1))
        return generateSequence(boundary(date)) { it + 3_600_000L }.takeWhile { it < end }.map { start ->
            val stop = minOf(start + 3_600_000L, end)
            val amount = sessions.sumOf { session ->
                session.activeMillis(pausesBySession[session.id].orEmpty(), now, start, stop)
            }
            HourTotal(Instant.ofEpochMilli(start).atZone(zone).hour, amount)
        }.toList()
    }

    fun streak(sessions: List<Session>, activityId: String, goalMinutes: Int): Int {
        require(goalMinutes > 0)
        val relevant = sessions.filter { it.activityId == activityId && it.startTime <= now }
        val first = relevant.minOfOrNull { localDate(it.startTime) } ?: return 0
        val daily = byDay(relevant, DateRange(first, today.plusDays(1)))
        val goal = goalMinutes * 60_000L
        fun met(date: LocalDate) = daily.getOrDefault(DayActivity(date, activityId), 0) >= goal
        var date = if (met(today)) today else today.minusDays(1)
        var count = 0
        while (date >= first && met(date)) {
            count++
            date = date.minusDays(1)
        }
        return count
    }

    companion object {
        fun changePercent(current: Long, previous: Long): Double? =
            when {
                previous > 0 -> (current.toDouble() / previous - 1) * 100
                current == 0L -> 0.0
                else -> null
            }
    }
}

fun Map<DayActivity, Long>.byActivity(): Map<String, Long> =
    entries.groupingBy { it.key.activityId }.fold(0L) { total, entry -> total + entry.value }

fun Map<DayActivity, Long>.dayTotals(): Map<LocalDate, Long> =
    entries.groupingBy { it.key.date }.fold(0L) { total, entry -> total + entry.value }
