package com.fabricioarce.cronos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters.previousOrSame

@Composable
private fun intensity(level: Int): Color {
    val empty = MaterialTheme.colorScheme.surfaceVariant
    return if (level == 0) empty else lerp(empty, MaterialTheme.colorScheme.primary, level / 4f)
}

@Composable
fun CalendarScreen(document: Backup, stats: TimeStats) {
    val last = stats.today
    val first = last.minusMonths(12).plusDays(1)
    val firstColumn = first.with(previousOrSame(document.weekStart()))
    val weeks = (ChronoUnit.DAYS.between(firstColumn, last) / 7).toInt() + 1
    val range = DateRange(first, last.plusDays(1))
    val daily = stats.byDay(document.sessions, range).dayTotals()
    var selectedValue by rememberSaveable { mutableStateOf<Long?>(null) }
    val selectedDate = selectedValue?.let(LocalDate::ofEpochDay)?.takeIf { it in first..last } ?: last
    val scroll = rememberScrollState()
    LaunchedEffect(firstColumn) { scroll.scrollTo(Int.MAX_VALUE) }
    Page {
        PageHeading("ACTIVIDAD  /  12 MESES", "Calendario", "Cada cuadro representa un día.")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.weight(1f)) { Eyebrow("DÍAS ACTIVOS"); SectionTitle("${daily.size}") }
            Panel(Modifier.weight(1f)) { Eyebrow("TIEMPO TOTAL"); SectionTitle(duration(daily.values.sum())) }
        }
        Panel {
            SectionTitle("Mapa de actividad")
            Muted("Desliza para ver más meses y toca un día para ver su total.")
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Spacer(Modifier.height(28.dp))
                    (0L..6).forEach { index ->
                        val day = document.weekStart().plus(index)
                        Box(Modifier.height(22.dp).width(29.dp), contentAlignment = Alignment.CenterStart) {
                            Text(day.getDisplayName(TextStyle.SHORT, spanish), fontSize = 10.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                Row(Modifier.weight(1f).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    (0 until weeks).forEach { week ->
                        val start = firstColumn.plusWeeks(week.toLong())
                        val month = (0L..6).firstOrNull { start.plusDays(it).dayOfMonth == 1 }
                            ?.let { start.plusDays(it).formatted("MMM").trimEnd('.') }
                        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Box(Modifier.height(28.dp).width(22.dp), contentAlignment = Alignment.CenterStart) {
                                if (month != null) Text(month.trimEnd('.'), fontSize = 9.sp, maxLines = 1,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            (0L..6).forEach { offset ->
                                val date = start.plusDays(offset)
                                if (date < first || date > last) Spacer(Modifier.size(22.dp)) else {
                                    val millis = daily.getOrDefault(date, 0)
                                    val level = when {
                                        millis <= 0 -> 0
                                        millis < 3_600_000L -> 1
                                        millis < 7_200_000L -> 2
                                        millis < 14_400_000L -> 3
                                        else -> 4
                                    }
                                    val shape = RoundedCornerShape(5.dp)
                                    val border = if (selectedDate == date) MaterialTheme.colorScheme.onSurface else Color.Transparent
                                    Box(Modifier.size(22.dp).background(intensity(level), shape).border(2.dp, border, shape)
                                        .clickable { selectedValue = date.toEpochDay() }.semantics {
                                            contentDescription = "${date.formatted("d MMMM yyyy")}: ${duration(millis)}"
                                            selected = selectedDate == date
                                        })
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically) {
                Muted("Menos")
                (0..4).forEach { Box(Modifier.size(13.dp).background(intensity(it), RoundedCornerShape(3.dp))) }
                Muted("Más")
            }
        }
        Panel {
            Eyebrow("DÍA SELECCIONADO")
            SectionTitle(selectedDate.formatted("d 'de' MMMM 'de' yyyy"))
            Text(duration(daily.getOrDefault(selectedDate, 0)), style = MaterialTheme.typography.headlineSmall)
        }
    }
}

@Composable
fun Goals(document: Backup, stats: TimeStats) {
    val daily = stats.byDay(document.sessions, Period.DAY.range(stats.today, document.weekStart())).byActivity()
    val weekly = stats.byDay(document.sessions, Period.WEEK.range(stats.today, document.weekStart())).byActivity()
    val activities = document.activities.filter { it.dailyMinutes != null || it.weeklyMinutes != null }
    val met = activities.count { it.dailyMinutes != null && daily.getOrDefault(it.id, 0) >= it.dailyMinutes * 60_000L }
    Page {
        PageHeading("CONSTANCIA  /  CRONOS", "Metas", "Sigue tu progreso diario y semanal.")
        Panel {
            Eyebrow("OBJETIVOS DIARIOS ALCANZADOS")
            Text("$met de ${activities.count { it.dailyMinutes != null }}", style = MaterialTheme.typography.headlineMedium)
            Muted("Una racha continúa mientras alcanzas tu meta cada día.")
        }
        if (activities.isEmpty()) EmptyPanel("Edita una actividad desde Inicio para definir su primera meta.")
        activities.forEach { activity ->
            Panel {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    ActivityMark(activity)
                    Column {
                        SectionTitle(activity.name)
                        val streak = activity.dailyMinutes?.let { stats.streak(document.sessions, activity.id, it) }
                        if (streak != null) Muted("Racha actual: $streak ${if (streak == 1) "día" else "días"}")
                        else Muted("Sin meta diaria")
                    }
                }
                activity.dailyMinutes?.let { GoalBar("Hoy", daily.getOrDefault(activity.id, 0), it) }
                activity.weeklyMinutes?.let { GoalBar("Esta semana", weekly.getOrDefault(activity.id, 0), it) }
            }
        }
    }
}
