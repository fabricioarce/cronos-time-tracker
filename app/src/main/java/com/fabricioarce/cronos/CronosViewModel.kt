package com.fabricioarce.cronos

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FileFormat(val mime: String, val extension: String) {
    CSV("text/csv", "csv"),
    JSON("application/json", "json"),
}

class CronosViewModel(private val app: Application) : AndroidViewModel(app) {
    private val repository = CronosRepository(CronosDatabase.get(app))
    val document = repository.documents.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val messages = Channel<String>(Channel.BUFFERED)
    val notices = messages.receiveAsFlow()

    init {
        viewModelScope.launch {
            document.collect { if (it != null) updateTimerNotification(app, it) }
        }
    }

    private fun operate(success: String? = null, action: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                action()
                if (success != null) messages.send(success)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                messages.send(when (error) {
                    is IllegalArgumentException -> error.message?.takeUnless { it == "Failed requirement." }
                        ?: "Los datos no son válidos."
                    else -> "No se pudo completar la operación."
                })
            }
        }
    }

    fun save(category: Category) = operate { repository.saveCategory(category) }
    fun save(activity: Activity) = operate { repository.saveActivity(activity) }
    fun save(session: Session) = operate { repository.saveSession(session) }
    fun deleteCategory(id: String) = operate { repository.deleteCategory(id) }
    fun deleteActivity(id: String) = operate { repository.deleteActivity(id) }
    fun deleteSession(id: String) = operate { repository.deleteSession(id) }
    fun timer(activityId: String) = operate { repository.toggleTimer(activityId, System.currentTimeMillis()) }
    fun pause(sessionId: String) = operate { repository.togglePause(sessionId, System.currentTimeMillis()) }
    fun saveCounter(id: String?, name: String, value: Int, color: Long) = operate {
        repository.saveCounter(id, name.trim(), value, color, System.currentTimeMillis())
    }
    fun adjustCounter(id: String, delta: Int) = operate { repository.adjustCounter(id, delta) }
    fun deleteCounter(id: String) = operate { repository.deleteCounter(id) }
    fun saveCounterNote(counterId: String, existing: CounterNote?, text: String) = operate {
        repository.saveCounterNote(existing?.copy(text = text.trim())
            ?: CounterNote(newId(), counterId, text.trim(), System.currentTimeMillis()))
    }
    fun deleteCounterNote(id: String) = operate { repository.deleteCounterNote(id) }
    fun preferences(change: (Preferences) -> Preferences) = operate {
        repository.updatePreferences(System.currentTimeMillis(), change)
    }

    fun export(uri: Uri, format: FileFormat) = operate("Archivo exportado.") {
        val backup = repository.snapshot()
        withContext(Dispatchers.IO) {
            val destination = checkNotNull(app.contentResolver.openOutputStream(uri, "wt"))
            destination.bufferedWriter().use { writer ->
                when (format) {
                    FileFormat.CSV -> CsvFiles.write(backup, writer)
                    FileFormat.JSON -> writer.write(BackupFiles.encode(backup))
                }
            }
        }
    }

    fun restore(uri: Uri) = operate("Copia restaurada.") {
        val backup = withContext(Dispatchers.IO) {
            val input = checkNotNull(app.contentResolver.openInputStream(uri))
            try {
                input.bufferedReader().use { BackupFiles.decode(it.readText()) }
            } catch (error: UnsupportedBackupVersion) {
                throw error
            } catch (error: IllegalArgumentException) {
                throw IllegalArgumentException("La copia no es válida o no es compatible.", error)
            }
        }
        repository.restore(backup)
    }

    fun seedDemo() = operate {
        if (!BuildConfig.DEBUG) return@operate
        val date = LocalDate.now()
        val zone = ZoneId.systemDefault()
        val now = System.currentTimeMillis()
        val categories = listOf(
            Category(newId(), "Estudio", 0xFF42816C),
            Category(newId(), "Personal", 0xFF7464A8),
        )
        val activities = listOf(
            Activity(newId(), "Programación", 0xFF42816C, "⌘", categories[0].id, 90, 500),
            Activity(newId(), "Matemáticas", 0xFFD58B45, "∑", categories[0].id, 60, 240),
            Activity(newId(), "Lectura", 0xFF7464A8, "◇", categories[1].id, 35, 135),
            Activity(newId(), "Ejercicio", 0xFF558DAD, "↗", categories[1].id, null, 180),
        )
        val sessions = (0..350).flatMap { offset ->
            activities.mapIndexedNotNull { index, activity ->
                if (offset > 0 && (offset * (index + 3) + index * 11) % 19 < 9) return@mapIndexedNotNull null
                val start = (if (offset == 0) now - (index + 1) * 8_400_000L
                    else date.minusDays(offset.toLong()).atTime(LocalTime.of(8 + index * 3, 0))
                        .atZone(zone).toInstant().toEpochMilli())
                val minutes = if (offset == 0) listOf(104, 68, 39, 28)[index]
                    else (offset * 13 + index * 29) % 100 + 20
                Session(newId(), activity.id, start, start + minutes * 60_000L,
                    if (offset == 0 && index == 0) "Proyecto personal" else "")
            }
        }
        repository.seedDemo(Backup(categories = categories, activities = activities, sessions = sessions))
    }
}
