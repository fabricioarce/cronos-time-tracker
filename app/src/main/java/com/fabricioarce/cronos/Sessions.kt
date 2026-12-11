package com.fabricioarce.cronos

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.res.Configuration
import android.view.ContextThemeWrapper
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private fun Long.local() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

private fun Long.dateTime() = local().format(DateTimeFormatter.ofPattern("d MMM yy · HH:mm", spanish))

internal fun ZonedDateTime.withPickerSelection(date: LocalDate, hour: Int, minute: Int): Long {
    val selected = if (hour == this.hour && minute == this.minute) date.atTime(toLocalTime())
        else date.atTime(hour, minute)
    return ZonedDateTime.ofLocal(selected, zone, offset).toInstant().toEpochMilli()
}

@Composable
fun Sessions(document: Backup, now: Long, model: CronosViewModel) {
    var editing by remember { mutableStateOf<Session?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Session?>(null) }
    var filter by remember { mutableStateOf<String?>(null) }
    val activities = document.activities.associateBy { it.id }
    val sessions = document.sessions.filter { filter == null || it.activityId == filter }
    LazyColumn(contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            PageHeading("HISTORIAL  /  CRONOS", "Sesiones", "Revisa o corrige tus registros.") {
                FilledTonalIconButton(enabled = document.activities.isNotEmpty(),
                    onClick = { editing = null; showEditor = true }) { Icon(Icons.Default.Add, "Añadir sesión") }
            }
        }
        if (document.activities.isNotEmpty()) {
            item {
                Choice(listOf<Activity?>(null) + document.activities, "Actividad", activities[filter]?.name ?: "Todas",
                    { it?.name ?: "Todas" }) { filter = it?.id }
            }
        }
        if (sessions.isEmpty()) item {
            EmptyPanel(if (activities.isEmpty()) "Crea una actividad desde Inicio para empezar."
                else "No hay sesiones con este filtro. Puedes añadir una manualmente.")
        }
        sessions.groupBy { it.startTime.local().toLocalDate() }.forEach { (date, group) ->
            item(key = "header-$date") { Eyebrow(date.formatted("EEEE d 'de' MMMM · yyyy").uppercase(spanish)) }
            items(group, key = { "session-${it.id}" }) { session ->
                val activity = activities[session.activityId]
                val active = session.endTime == null
                val pauses = document.pausesBySession[session.id].orEmpty()
                val paused = pauses.any { it.endTime == null }
                val elapsed = session.activeMillis(pauses, now)
                Panel {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        activity?.let { ActivityMark(it) }
                        Column(Modifier.weight(1f)) {
                            SectionTitle(activity?.name ?: "Actividad")
                            Muted(when {
                                paused -> "En pausa · ${clock(elapsed)}"
                                active -> "En curso · ${clock(elapsed)}"
                                else -> duration(elapsed)
                            })
                        }
                        if (active) TextButton(onClick = { model.timer(session.activityId) }) { Text("Detener") }
                        else IconButton(onClick = { editing = session; showEditor = true }) {
                            Icon(Icons.Default.Edit, "Editar sesión")
                        }
                        IconButton(onClick = { deleting = session }) {
                            Icon(Icons.Default.Delete, "Eliminar sesión")
                        }
                    }
                    Muted("${session.startTime.dateTime()} → ${session.endTime?.dateTime() ?: "Ahora"}")
                    if (active) TextButton(onClick = { model.pause(session.id) }) {
                        Text(if (paused) "Reanudar" else "Pausar")
                    }
                    if (session.note.isNotBlank()) Text(session.note, maxLines = 3, overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
    if (showEditor) SessionEditor(editing, document.pausesBySession[editing?.id].orEmpty(),
        document.activities, now, { showEditor = false }, model)
    deleting?.let { session ->
        ConfirmDelete("¿Eliminar sesión?", "Se quitará del historial y de las estadísticas.", { deleting = null }) {
            model.deleteSession(session.id)
            deleting = null
        }
    }
}

@Composable
private fun DateTimeField(label: String, value: Long, onValue: (Long) -> Unit) {
    val activity = checkNotNull(LocalActivity.current)
    val context = remember(activity) {
        ContextThemeWrapper(activity, android.R.style.Theme_Material_Light_Dialog_Alert).apply {
            applyOverrideConfiguration(Configuration().apply { setLocale(spanish) })
        }
    }
    val dateTime = value.local()
    fun update(date: LocalDate, hour: Int, minute: Int) {
        onValue(dateTime.withPickerSelection(date, hour, minute))
    }
    Column {
        Muted(label)
        Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            OutlinedButton(onClick = {
                DatePickerDialog(context, { _, year, month, day ->
                    update(LocalDate.of(year, month + 1, day), dateTime.hour, dateTime.minute)
                }, dateTime.year, dateTime.monthValue - 1, dateTime.dayOfMonth).apply {
                    datePicker.dispatchConfigurationChanged(context.resources.configuration)
                    show()
                }
            }) { Text(dateTime.toLocalDate().formatted("d MMM yyyy")) }
            OutlinedButton(onClick = {
                TimePickerDialog(context, { _, hour, minute ->
                    update(dateTime.toLocalDate(), hour, minute)
                }, dateTime.hour, dateTime.minute, true).show()
            }) { Text(dateTime.format(DateTimeFormatter.ofPattern("HH:mm", spanish))) }
        }
    }
}

@Composable
private fun SessionEditor(
    session: Session?, pauses: List<SessionPause>, activities: List<Activity>, now: Long,
    close: () -> Unit, model: CronosViewModel,
) {
    var activityId by remember { mutableStateOf(session?.activityId ?: activities.firstOrNull()?.id) }
    var start by remember { mutableLongStateOf(session?.startTime ?: (now / 60_000 - 30) * 60_000) }
    var end by remember { mutableLongStateOf(session?.endTime ?: now / 60_000 * 60_000) }
    var note by remember { mutableStateOf(session?.note.orEmpty()) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (session == null) "Añadir sesión" else "Editar sesión") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Choice(activities, "Actividad", activities.firstOrNull { it.id == activityId }?.name ?: "Elegir",
                    { it.name }) { activityId = it.id }
                DateTimeField("Inicio", start) { start = it }
                DateTimeField("Fin", end) { end = it }
                if (end <= start) Text("El fin debe ser posterior al inicio.", color = MaterialTheme.colorScheme.error)
                if (session != null) {
                    val pausedMillis = session.copy(startTime = start, endTime = end).pausedMillis(pauses, now)
                    Muted("Tiempo en pausa: ${clock(pausedMillis)}")
                }
                OutlinedTextField(note, { note = it }, label = { Text("Nota (opcional)") }, maxLines = 3)
            }
        },
        confirmButton = {
            TextButton(enabled = activityId != null && end > start, onClick = {
                val id = activityId ?: return@TextButton
                model.save(Session(session?.id ?: newId(), id, start, end, note.trim()))
                close()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } },
    )
}
