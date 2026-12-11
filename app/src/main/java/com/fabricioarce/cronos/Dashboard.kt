package com.fabricioarce.cronos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun Dashboard(
    document: Backup, stats: TimeStats, now: Long, model: CronosViewModel,
    openSettings: () -> Unit, openCounters: () -> Unit,
) {
    val today = stats.byDay(document.sessions, Period.DAY.range(stats.today, document.weekStart())).byActivity()
    val week = stats.byDay(document.sessions, Period.WEEK.range(stats.today, document.weekStart())).byActivity()
    val month = stats.byDay(document.sessions, Period.MONTH.range(stats.today, document.weekStart())).values.sum()
    val running = document.sessions.filter { it.endTime == null }.associateBy { it.activityId }
    val categories = document.categories.associateBy { it.id }
    var editing by remember { mutableStateOf<Activity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    Page {
        PageHeading("CRONOS  /  REGISTRO DE TIEMPO", "Tu tiempo", stats.today.formatted("EEEE, d 'de' MMMM")
            .replaceFirstChar { it.titlecase(spanish) }) {
            FilledTonalIconButton(onClick = openCounters) {
                Icon(counterIcon, "Contadores")
            }
            FilledTonalIconButton(onClick = openSettings) {
                Icon(Icons.Default.Settings, "Ajustes")
            }
        }
        Column(
            Modifier.fillMaxWidth().background(
                Brush.linearGradient(listOf(Color(0xFF143B31), Color(0xFF256A50))), RoundedCornerShape(25.dp),
            ).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            Text("TIEMPO REGISTRADO HOY", color = Color(0xFFC0E9D2), style = MaterialTheme.typography.labelMedium)
            Text(duration(today.values.sum()), color = Color.White, style = MaterialTheme.typography.displaySmall,
                fontWeight = FontWeight.Bold)
            Text(if (running.isEmpty()) "Un momento a la vez." else "Cronómetros activos: ${running.size}",
                color = Color(0xFFC0E9D2), style = MaterialTheme.typography.bodySmall)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.weight(1f)) { Eyebrow("ESTA SEMANA"); SectionTitle(duration(week.values.sum())) }
            Panel(Modifier.weight(1f)) { Eyebrow("ESTE MES"); SectionTitle(duration(month)) }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            SectionTitle("Actividades")
            TextButton(onClick = { editing = null; showEditor = true }) {
                Icon(Icons.Default.Add, null, Modifier.size(18.dp))
                Text(" Nueva")
            }
        }
        if (document.activities.isEmpty()) EmptyPanel("Crea una actividad para iniciar tu primer cronómetro.")
        document.activities.forEach { activity ->
            val session = running[activity.id]
            val pauses = document.pausesBySession[session?.id].orEmpty()
            val paused = pauses.any { it.endTime == null }
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityMark(activity)
                    Column(Modifier.weight(1f)) {
                        SectionTitle(activity.name)
                        Muted(session?.let {
                            val elapsed = clock(it.activeMillis(pauses, now))
                            if (paused) "En pausa · $elapsed" else elapsed
                        }
                            ?: categories[activity.categoryId]?.name.orEmpty().ifEmpty { "Sin categoría" })
                    }
                    IconButton(onClick = { editing = activity; showEditor = true }) {
                        Icon(Icons.Default.Edit, "Editar ${activity.name}", Modifier.size(19.dp))
                    }
                    FilledTonalIconButton(onClick = { model.timer(activity.id) }) {
                        if (session == null) Icon(Icons.Default.PlayArrow, "Iniciar ${activity.name}") else {
                            Box(
                                Modifier.size(13.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp))
                                    .semantics { contentDescription = "Detener ${activity.name}" },
                            )
                        }
                    }
                }
                if (session != null) TextButton(onClick = { model.pause(session.id) }) {
                    Text(if (paused) "Reanudar" else "Pausar")
                }
                activity.dailyMinutes?.let { GoalBar("Meta diaria", today.getOrDefault(activity.id, 0), it) }
                activity.weeklyMinutes?.let { GoalBar("Meta semanal", week.getOrDefault(activity.id, 0), it) }
            }
        }
        CountersSummary(document.counters, model, openCounters)
        SectionTitle("Distribución de hoy")
        Distribution(document.activities.mapNotNull { activity ->
            today[activity.id]?.let { Slice(activity.name, activity.color, it) }
        })
    }
    if (showEditor) ActivityEditor(editing, document.categories, { showEditor = false }, model)
}
