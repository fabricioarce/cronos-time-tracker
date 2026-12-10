package com.fabricioarce.cronos

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionPickerTest {
    @Test fun confirmingUnchangedSelectionPreservesSubMinuteDuration() {
        val start = ZonedDateTime.parse("2026-12-10T09:03:12.345Z")
        val end = ZonedDateTime.parse("2026-12-10T09:03:40.678Z")
        val date = start.toLocalDate()
        val newStart = start.withPickerSelection(date, 9, 3)
        val newEnd = end.withPickerSelection(date, 9, 3)
        assertEquals(start.toInstant().toEpochMilli(), newStart)
        assertEquals(28_333L, newEnd - newStart)
    }

    @Test fun changingTimeResetsSubMinutePrecisionAndKeepsOffsetDuringOverlap() {
        val zone = ZoneId.of("America/New_York")
        val original = Instant.parse("2026-11-01T06:15:16.789Z").atZone(zone)
        val edited = original.withPickerSelection(original.toLocalDate(), 1, 45)
        assertEquals(Instant.parse("2026-11-01T06:45:00Z").toEpochMilli(), edited)
    }

    @Test fun changingOnlyDatePreservesSubMinuteDuration() {
        val start = ZonedDateTime.parse("2026-12-10T09:03:12.345Z")
        val end = ZonedDateTime.parse("2026-12-10T09:03:40.678Z")
        val date = start.toLocalDate().plusDays(1)
        val newStart = start.withPickerSelection(date, 9, 3)
        val newEnd = end.withPickerSelection(date, 9, 3)
        assertEquals(Instant.parse("2026-12-11T09:03:12.345Z").toEpochMilli(), newStart)
        assertEquals(28_333L, newEnd - newStart)
    }

    @Test fun movingStartIntoEndMinuteDoesNotCarryLaterHiddenSeconds() {
        val start = ZonedDateTime.parse("2026-12-10T09:03:50.345Z")
        val end = Instant.parse("2026-12-10T09:04:20.678Z")
        val edited = start.withPickerSelection(start.toLocalDate(), 9, 4)
        assertEquals(Instant.parse("2026-12-10T09:04:00Z").toEpochMilli(), edited)
        assertEquals(20_678L, end.toEpochMilli() - edited)
    }

    @Test fun unchangedMinuteKeepsManualEntryOnMinuteBoundary() {
        val original = Instant.parse("2026-12-10T09:03:00Z").atZone(ZoneOffset.UTC)
        assertEquals(original.toInstant().toEpochMilli(), original.withPickerSelection(original.toLocalDate(), 9, 3))
    }

    @Test(expected = java.time.DateTimeException::class)
    fun rejectsInvalidHour() {
        val date = LocalDate.of(2026, 12, 10)
        date.atStartOfDay(ZoneOffset.UTC).withPickerSelection(date, 24, 0)
    }
}
