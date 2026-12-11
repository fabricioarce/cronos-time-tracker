package com.fabricioarce.cronos

import java.io.StringWriter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FilesTest {
    private val data = Backup(
        categories = listOf(Category("c", "Estudio", 0xFF42816C)),
        activities = listOf(Activity("a", "Kotlin, \"Compose\"", 0xFF42816C, "◇", "c", 40, 150)),
        sessions = listOf(Session("s", "a", 1000, 61000, "nota\nnueva"), Session("r", "a", 100000)),
        preferences = Preferences(weekStart = 7, theme = AppTheme.DARK),
    )

    @Test fun backupPreservesSettingsRunningSessionAndEmptyDatabase() {
        assertEquals(data, BackupFiles.decode(BackupFiles.encode(data)))
        assertEquals(Backup(), BackupFiles.decode(BackupFiles.encode(Backup())))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsUnrelatedDocument() {
        BackupFiles.decode("{}")
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsDanglingReference() {
        BackupFiles.decode(BackupFiles.encode(data.copy(activities = emptyList())))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsZeroLengthSession() {
        BackupFiles.decode(BackupFiles.encode(data.copy(sessions = listOf(Session("bad", "a", 1000, 1000)))))
    }

    @Test fun csvEscapesQuotesAndNewlinesAndLeavesRunningEndBlank() {
        val output = StringWriter()
        CsvFiles.write(data, output)
        assertTrue(output.toString().contains(
            "\"Kotlin, \"\"Compose\"\"\",Estudio,1970-01-01T00:00:01Z,1970-01-01T00:01:01Z,60,\"nota\nnueva\",0\r\n",
        ))
        assertTrue(output.toString().endsWith("1970-01-01T00:01:40Z,,,,\r\n"))
        val empty = StringWriter()
        CsvFiles.write(Backup(), empty)
        assertEquals("Actividad,Categoría,Inicio (UTC),Fin (UTC),Duración (segundos),Nota,Pausa (segundos)\r\n", empty.toString())
    }

    @Test fun backupAndCsvPreservePausesAndNetDuration() {
        val backup = data.copy(pauses = listOf(SessionPause("p", "s", 10_000, 20_000), SessionPause("o", "r", 101_000)))
        assertEquals(backup, BackupFiles.decode(BackupFiles.encode(backup)))
        val output = StringWriter()
        CsvFiles.write(backup, output)
        assertTrue(output.toString().contains(",50,\"nota\nnueva\",10\r\n"))
    }

    @Test fun readsOriginalBackupWithoutPauses() {
        val backup = BackupFiles.decode("""{"version":1,"categories":[],"activities":[],"sessions":[],"preferences":{}}""")
        assertEquals(Backup(version = 1), backup)
        assertEquals(2, BackupFiles.decode(BackupFiles.encode(backup)).version)
    }

    @Test fun rejectsNewerBackupVersionBeforeReadingItsContents() {
        val error = assertThrows(UnsupportedBackupVersion::class.java) {
            BackupFiles.decode("""{"version":3}""")
        }
        assertEquals("La versión de la copia no es compatible.", error.message)
    }

    @Test fun backupRoundTripsCountersAndNotesAlongsidePausesButCsvOmitsCounters() {
        val backup = data.copy(
            pauses = listOf(SessionPause("p", "s", 10_000, 20_000)),
            counters = listOf(Counter("counter", "Problemas resueltos", 3, 0xFF42816C, 25_000, 0)),
            counterNotes = listOf(CounterNote("note", "counter", "Practiqué grafos", 26_000)),
        )
        assertEquals(backup, BackupFiles.decode(BackupFiles.encode(backup)))
        val output = StringWriter()
        val sessionsOnly = StringWriter()
        CsvFiles.write(backup, output)
        CsvFiles.write(backup.copy(counters = emptyList(), counterNotes = emptyList()), sessionsOnly)
        assertEquals(sessionsOnly.toString(), output.toString())
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsCounterNoteWithNoCounter() {
        BackupFiles.validate(data.copy(counterNotes = listOf(CounterNote("note", "missing", "Texto", 0))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOversizeCounterNote() {
        val counter = Counter("counter", "Problemas", 0, 0, 0, 0)
        BackupFiles.validate(data.copy(counters = listOf(counter),
            counterNotes = listOf(CounterNote("note", counter.id, "x".repeat(COUNTER_NOTE_LIMIT + 1), 0))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsOverlappingPauses() {
        BackupFiles.validate(data.copy(pauses = listOf(SessionPause("p", "s", 2_000, 4_000),
            SessionPause("o", "s", 3_000, 5_000))))
    }
}
