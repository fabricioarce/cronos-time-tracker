package com.fabricioarce.cronos

import java.io.StringWriter
import org.junit.Assert.assertEquals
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
            "\"Kotlin, \"\"Compose\"\"\",Estudio,1970-01-01T00:00:01Z,1970-01-01T00:01:01Z,60,\"nota\nnueva\"\r\n",
        ))
        assertTrue(output.toString().endsWith("1970-01-01T00:01:40Z,,,\r\n"))
        val empty = StringWriter()
        CsvFiles.write(Backup(), empty)
        assertEquals("Actividad,Categoría,Inicio (UTC),Fin (UTC),Duración (segundos),Nota\r\n", empty.toString())
    }
}
