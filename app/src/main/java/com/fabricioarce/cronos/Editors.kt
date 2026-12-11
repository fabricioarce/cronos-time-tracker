package com.fabricioarce.cronos

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.math.RoundingMode

@Composable
fun <T> Choice(options: List<T>, label: String, current: String, caption: (T) -> String, choose: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("$label: $current  ▾") }
        DropdownMenu(expanded, { expanded = false }) {
            options.forEach { value ->
                DropdownMenuItem(text = { Text(caption(value)) }, onClick = { choose(value); expanded = false })
            }
        }
    }
}

@Composable
internal fun ColorPicker(color: Long, onColor: (Long) -> Unit) {
    val names = listOf("Verde", "Azul", "Morado", "Naranja", "Rosa", "Oliva", "Turquesa", "Marrón")
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Muted("Color")
        palette.chunked(4).forEachIndexed { row, colors ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                colors.forEachIndexed { index, option ->
                    Box(
                        Modifier.size(48.dp).clickable { onColor(option) }
                            .semantics { contentDescription = names[row * 4 + index]; selected = color == option },
                    ) {
                        val ring = if (color == option) MaterialTheme.colorScheme.onSurface else Color.Transparent
                        Box(Modifier.size(34.dp).align(androidx.compose.ui.Alignment.Center)
                            .background(Color(option), CircleShape).border(3.dp, ring, CircleShape))
                    }
                }
            }
        }
    }
}

@Composable
fun ConfirmDelete(subject: String, message: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(subject) },
        text = { Text(message) },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Eliminar", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    )
}

@Composable
fun CategoryEditor(category: Category?, close: () -> Unit, model: CronosViewModel) {
    var name by remember { mutableStateOf(category?.name.orEmpty()) }
    var color by remember { mutableLongStateOf(category?.color ?: palette.first()) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (category == null) "Nueva categoría" else "Editar categoría") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                ColorPicker(color) { color = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = {
                model.save(Category(category?.id ?: newId(), name.trim(), color))
                close()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } },
    )
}

private fun String.toGoalMinutes(max: Int): Int? = trim().replace(',', '.').toBigDecimalOrNull()
    ?.multiply(60.toBigDecimal())?.setScale(0, RoundingMode.HALF_UP)
    ?.takeIf { it >= 1.toBigDecimal() && it <= max.toBigDecimal() }?.toInt()

private fun Int?.toHoursField(): String = this?.let {
    it.toBigDecimal().divide(60.toBigDecimal(), 2, RoundingMode.HALF_UP).stripTrailingZeros()
        .toPlainString().replace('.', ',')
}.orEmpty()

@Composable
fun ActivityEditor(activity: Activity?, categories: List<Category>, close: () -> Unit, model: CronosViewModel) {
    var name by remember { mutableStateOf(activity?.name.orEmpty()) }
    var color by remember { mutableLongStateOf(activity?.color ?: palette.first()) }
    var icon by remember { mutableStateOf(activity?.icon ?: "◇") }
    var category by remember { mutableStateOf(activity?.categoryId) }
    var daily by remember { mutableStateOf(activity?.dailyMinutes.toHoursField()) }
    var weekly by remember { mutableStateOf(activity?.weeklyMinutes.toHoursField()) }
    var deleting by remember { mutableStateOf(false) }
    val dailyMinutes = daily.toGoalMinutes(1440)
    val weeklyMinutes = weekly.toGoalMinutes(10080)
    val dailyError = daily.isNotBlank() && dailyMinutes == null
    val weeklyError = weekly.isNotBlank() && weeklyMinutes == null
    if (deleting && activity != null) {
        ConfirmDelete("¿Eliminar actividad?", "También se eliminarán sus sesiones y cronómetros.", { deleting = false }) {
            model.deleteActivity(activity.id)
            close()
        }
        return
    }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (activity == null) "Nueva actividad" else "Editar actividad") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                Choice(listOf<Category?>(null) + categories, "Categoría",
                    categories.firstOrNull { it.id == category }?.name ?: "Sin categoría",
                    { it?.name ?: "Sin categoría" }) { category = it?.id }
                Muted("Icono")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("◇", "⌘", "∑", "↗").forEach { value ->
                        FilterChip(icon == value, { icon = value }, label = { Text(value) })
                    }
                }
                ColorPicker(color) { color = it }
                OutlinedTextField(daily, { daily = it }, label = { Text("Meta diaria (horas)") },
                    isError = dailyError, supportingText = if (dailyError) ({ Text("Entre 1 minuto y 24 horas") }) else null,
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(weekly, { weekly = it }, label = { Text("Meta semanal (horas)") },
                    isError = weeklyError, supportingText = if (weeklyError) ({ Text("Entre 1 minuto y 168 horas") }) else null,
                    singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                if (activity != null) TextButton(onClick = { deleting = true }) {
                    Text("Eliminar actividad", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank() && !dailyError && !weeklyError, onClick = {
                model.save(Activity(activity?.id ?: newId(), name.trim(), color, icon, category, dailyMinutes, weeklyMinutes))
                close()
            }) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } },
    )
}
