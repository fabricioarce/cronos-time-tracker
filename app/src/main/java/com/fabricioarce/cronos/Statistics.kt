package com.fabricioarce.cronos

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale

data class Slice(val name: String, val color: Long, val millis: Long)

@Composable
fun Distribution(slices: List<Slice>) {
    val visible = slices.filter { it.millis > 0 }.sortedByDescending { it.millis }
    if (visible.isEmpty()) {
        EmptyPanel("Todavía no hay tiempo registrado en este periodo.")
        return
    }
    val total = visible.sumOf { it.millis }
    Panel {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Box(Modifier.size(100.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(88.dp)) {
                    var angle = -90f
                    visible.forEach { slice ->
                        val sweep = 360f * (slice.millis.toDouble() / total).toFloat()
                        drawArc(Color(slice.color), angle, sweep, useCenter = false, style = Stroke(14.dp.toPx()))
                        angle += sweep
                    }
                }
                Text("100 %", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visible.forEach { slice ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        Dot(slice.color)
                        Text(slice.name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                        Muted(String.format(spanish, "%.0f %%", 100.0 * slice.millis / total))
                    }
                }
            }
        }
    }
}

private data class Bar(val label: String, val millis: Long)

private fun bars(
    period: Period,
    range: DateRange,
    daily: Map<LocalDate, Long>,
    sessions: List<Session>,
    stats: TimeStats,
): List<Bar> = when (period) {
    Period.DAY -> stats.byHour(sessions, range.start).map { Bar("%02d".format(Locale.ROOT, it.hour), it.millis) }
    Period.WEEK, Period.MONTH -> (0 until range.days).map { offset ->
        val date = range.start.plusDays(offset)
        Bar(date.formatted(if (period == Period.WEEK) "EEE" else "d"), daily.getOrDefault(date, 0))
    }
    Period.YEAR -> (0L..11).map { offset ->
        val month = range.start.plusMonths(offset)
        Bar(month.formatted("MMM"), daily.filterKeys { it.month == month.month }.values.sum())
    }
}

@Composable
private fun TrendChart(bars: List<Bar>) {
    val primary = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val peak = (bars.maxOfOrNull { it.millis } ?: 0).coerceAtLeast(1)
    val summary = bars.filter { it.millis > 0 }.joinToString("; ") { "${it.label}: ${duration(it.millis)}" }
    Panel {
        SectionTitle("Evolución")
        Canvas(Modifier.fillMaxWidth().height(119.dp).semantics {
            contentDescription = summary.ifEmpty { "Gráfico sin tiempo registrado" }
        }) {
            for (index in 0..3) {
                val y = size.height * index / 3
                drawLine(grid, Offset(0f, y), Offset(size.width, y))
            }
            val slot = size.width / bars.size.coerceAtLeast(1)
            bars.forEachIndexed { index, bar ->
                if (bar.millis > 0) {
                    val height = size.height * (bar.millis.toDouble() / peak).toFloat()
                    drawRoundRect(primary, Offset(index * slot + slot * 0.15f, size.height - height),
                        Size(slot * 0.7f, height), CornerRadius(4.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val step = if (bars.size <= 7) 1 else (bars.size - 1) / 4
            val visible = bars.indices.filter { it % step == 0 && it < bars.lastIndex } + bars.lastIndex
            visible.filter { it >= 0 }.forEach { Muted(bars[it].label) }
        }
    }
}

@Composable
fun Statistics(document: Backup, stats: TimeStats) {
    var period by rememberSaveable { mutableStateOf(Period.WEEK) }
    var anchorValue by rememberSaveable { mutableStateOf<Long?>(null) }
    var byCategory by rememberSaveable { mutableStateOf(false) }
    val anchor = anchorValue?.let(LocalDate::ofEpochDay) ?: stats.today
    val range = period.range(anchor, document.weekStart())
    val previous = period.range(period.move(range.start, -1), document.weekStart())
    val daily = stats.byDay(document.sessions, range)
    val total = daily.values.sum()
    val change = TimeStats.changePercent(total, stats.byDay(document.sessions, previous).values.sum())
    val byActivity = daily.byActivity()
    val activities = document.activities
    val activitySlices = activities.mapNotNull { a -> byActivity[a.id]?.let { Slice(a.name, a.color, it) } }
    val categories = document.categories.associateBy { it.id }
    val categorySlices = activities.groupBy { it.categoryId }.map { (id, items) ->
        val category = categories[id]
        Slice(category?.name ?: "Sin categoría", category?.color ?: 0xFF78867E,
            items.sumOf { byActivity.getOrDefault(it.id, 0) })
    }
    Page {
        PageHeading("ANÁLISIS  /  CRONOS", "Estadísticas", "Compara y entiende cómo usas tu tiempo.")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Period.entries.forEach { option ->
                FilterChip(period == option, { period = option }, label = { Text(option.label) })
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            IconButton(onClick = { anchorValue = period.move(range.start, -1).toEpochDay() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Periodo anterior")
            }
            val title = when (period) {
                Period.DAY -> range.start.formatted("d MMM yyyy")
                Period.WEEK -> "${range.start.formatted("d MMM")} – ${range.endExclusive.minusDays(1).formatted("d MMM yyyy")}"
                Period.MONTH -> range.start.formatted("MMMM yyyy")
                Period.YEAR -> range.start.formatted("yyyy")
            }
            SectionTitle(title)
            IconButton(onClick = { anchorValue = period.move(range.start, 1).toEpochDay() }) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Periodo siguiente")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.weight(1f)) {
                Eyebrow("TOTAL"); SectionTitle(duration(total))
                Muted(if (change == null) "Sin base anterior" else String.format(spanish, "%+.0f %% vs. anterior", change))
            }
            Panel(Modifier.weight(1f)) {
                Eyebrow("MEDIA DIARIA"); SectionTitle(duration(total / range.days))
                Muted(if (range.days == 1L) "1 día del periodo" else "${range.days} días del periodo")
            }
        }
        TrendChart(bars(period, range, daily.dayTotals(), document.sessions, stats))
        SectionTitle("Distribución")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!byCategory, { byCategory = false }, label = { Text("Por actividad") })
            FilterChip(byCategory, { byCategory = true }, label = { Text("Por categoría") })
        }
        Distribution(if (byCategory) categorySlices else activitySlices)
        SectionTitle("Actividades principales")
        val top = activitySlices.sortedByDescending { it.millis }.take(5)
        if (top.isEmpty()) EmptyPanel("Aún no hay actividades con tiempo en este periodo.") else Panel {
            top.forEachIndexed { index, activity ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Muted("${index + 1}.")
                    Dot(activity.color)
                    Text(activity.name, Modifier.weight(1f))
                    Muted(duration(activity.millis))
                }
            }
        }
    }
}
