package com.fabricioarce.cronos

import java.io.Writer
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull

internal class UnsupportedBackupVersion : IllegalArgumentException("La versión de la copia no es compatible.")

object BackupFiles {
    private val json = Json { prettyPrint = true; encodeDefaults = true; ignoreUnknownKeys = true }

    fun encode(backup: Backup): String = json.encodeToString(backup.copy(version = BACKUP_VERSION))

    fun decode(source: String): Backup {
        val fields = json.parseToJsonElement(source) as? JsonObject
        (fields?.get("version") as? JsonPrimitive)?.intOrNull?.let(::validateVersion)
        require(fields != null && fields.keys.containsAll(
            setOf("version", "categories", "activities", "sessions", "preferences"),
        )) { "El archivo no es una copia de Cronos." }
        return json.decodeFromString<Backup>(source).also(::validate)
    }

    private fun validateVersion(version: Int) {
        if (version !in 1..BACKUP_VERSION) throw UnsupportedBackupVersion()
    }

    fun validate(backup: Backup) {
        validateVersion(backup.version)
        val categories = backup.categories.map { it.id }.toSet()
        val activities = backup.activities.map { it.id }.toSet()
        require(categories.size == backup.categories.size && activities.size == backup.activities.size)
        require(backup.sessions.map { it.id }.toSet().size == backup.sessions.size)
        require(backup.categories.all { it.id.isNotBlank() && it.name.isNotBlank() })
        require(backup.activities.all {
            it.id.isNotBlank() && it.name.isNotBlank() &&
                (it.categoryId == null || it.categoryId in categories) &&
                (it.dailyMinutes == null || it.dailyMinutes in 1..1440) &&
                (it.weeklyMinutes == null || it.weeklyMinutes in 1..10080)
        })
        require(backup.sessions.all {
            it.id.isNotBlank() && it.activityId in activities &&
                (it.endTime == null || it.endTime > it.startTime)
        })
        require(backup.sessions.filter { it.endTime == null }.groupBy { it.activityId }
            .values.all { it.size == 1 })
        require(backup.preferences.concurrent || backup.sessions.count { it.endTime == null } <= 1)
        require(backup.preferences.id == 0 && backup.preferences.weekStart in 1..7)
        val sessions = backup.sessions.associateBy { it.id }
        require(backup.pauses.map { it.id }.toSet().size == backup.pauses.size)
        backup.pausesBySession.forEach { (id, pauses) ->
            val session = requireNotNull(sessions[id])
            var earliest = session.startTime
            pauses.sortedBy { it.startTime }.forEachIndexed { index, pause ->
                require(pause.id.isNotBlank() && pause.startTime >= earliest)
                val end = pause.endTime
                if (end == null) require(session.endTime == null && index == pauses.lastIndex)
                else {
                    require(end > pause.startTime && (session.endTime == null || end <= session.endTime))
                    earliest = end
                }
            }
        }
        val counters = backup.counters.map { it.id }.toSet()
        require(counters.size == backup.counters.size)
        require(backup.counters.all { it.id.isNotBlank() && it.name.isNotBlank() && it.value >= 0 })
        require(backup.counterNotes.map { it.id }.toSet().size == backup.counterNotes.size)
        require(backup.counterNotes.all {
            it.id.isNotBlank() && it.counterId in counters && it.text.isNotBlank() &&
                it.text.length <= COUNTER_NOTE_LIMIT
        })
    }
}

object CsvFiles {
    fun write(backup: Backup, output: Writer) {
        val activities = backup.activities.associateBy { it.id }
        val categories = backup.categories.associateBy { it.id }
        fun row(vararg values: String) {
            output.write(values.joinToString(",", transform = ::escape))
            output.write("\r\n")
        }
        row("Actividad", "Categoría", "Inicio (UTC)", "Fin (UTC)", "Duración (segundos)", "Nota", "Pausa (segundos)")
        backup.sessions.forEach { session ->
            val activity = activities[session.activityId]
            val pauses = backup.pausesBySession[session.id].orEmpty()
            row(
                activity?.name.orEmpty(),
                categories[activity?.categoryId]?.name.orEmpty(),
                Instant.ofEpochMilli(session.startTime).toString(),
                session.endTime?.let { Instant.ofEpochMilli(it).toString() }.orEmpty(),
                session.endTime?.let { (session.activeMillis(pauses, it) / 1000).toString() }.orEmpty(),
                session.note,
                session.endTime?.let { (session.pausedMillis(pauses, it) / 1000).toString() }.orEmpty(),
            )
        }
    }

    private fun escape(value: String): String {
        val escaped = if (value.trimStart().firstOrNull() in listOf('=', '+', '-', '@')) "'$value" else value
        return if (escaped.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
            "\"" + escaped.replace("\"", "\"\"") + "\""
        } else escaped
    }
}
