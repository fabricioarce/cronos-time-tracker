package com.fabricioarce.cronos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

val spanish: Locale = Locale.forLanguageTag("es")
val palette = listOf(
    0xFF42816CL, 0xFF558DADL, 0xFF7464A8L, 0xFFD58B45L,
    0xFFC36675L, 0xFF65834AL, 0xFF3E8F94L, 0xFF947561L,
)

fun duration(millis: Long): String {
    val minutes = millis.coerceAtLeast(0) / 60_000
    return if (minutes >= 60) "${minutes / 60} h ${minutes % 60} min" else "$minutes min"
}

fun clock(millis: Long): String {
    val seconds = millis.coerceAtLeast(0) / 1000
    return String.format(spanish, "%02d:%02d:%02d", seconds / 3600, seconds / 60 % 60, seconds % 60)
}

fun LocalDate.formatted(pattern: String) = format(DateTimeFormatter.ofPattern(pattern, spanish))
fun Backup.weekStart(): DayOfWeek = DayOfWeek.of(preferences.weekStart)

@Composable
fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        content = content,
    )
}

@Composable
fun PageHeading(kicker: String, title: String, subtitle: String, action: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Eyebrow(kicker)
            Text(title, style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}

@Composable
fun Eyebrow(text: String) {
    Text(text, color = MaterialTheme.colorScheme.primary, fontSize = 11.sp, letterSpacing = 1.7.sp,
        fontWeight = FontWeight.Bold)
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(21.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
fun Muted(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
}

@Composable
fun ActivityMark(activity: Activity) {
    Box(
        Modifier.size(42.dp).background(Color(activity.color), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(activity.icon, color = Color.White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun Dot(color: Long) {
    Box(Modifier.size(10.dp).background(Color(color), CircleShape))
}

@Composable
fun GoalBar(label: String, value: Long, goalMinutes: Int) {
    val target = goalMinutes * 60_000L
    val progress = (value.toFloat() / target).coerceIn(0f, 1f)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(label)
            Muted("${duration(value)} / ${duration(target)}")
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth(),
            trackColor = MaterialTheme.colorScheme.surfaceVariant,
        )
    }
}

@Composable
fun EmptyPanel(text: String) {
    Panel { Muted(text) }
}
