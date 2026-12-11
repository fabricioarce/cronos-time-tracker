package com.fabricioarce.cronos

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun Counters(document: Backup, model: CronosViewModel, open: (String) -> Unit, back: () -> Unit) {
    var editing by remember { mutableStateOf<Counter?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Counter?>(null) }
    Page {
        PageHeading("CRONOS  /  REGISTRO MANUAL", "Contadores", "Cuenta lo que tú decidas.") {
            TextButton(onClick = back) { Text("Volver") }
        }
        TextButton(onClick = { editing = null; showEditor = true }) {
            Icon(Icons.Default.Add, null)
            Text(" Nuevo contador")
        }
        if (document.counters.isEmpty()) EmptyPanel("Crea un contador para empezar.")
        document.counters.forEach { counter ->
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable { open(counter.id) }) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Dot(counter.color)
                            SectionTitle(counter.name)
                        }
                        Muted("Ver mini notas")
                    }
                    IconButton(onClick = { editing = counter; showEditor = true }) {
                        Icon(Icons.Default.Edit, "Editar ${counter.name}")
                    }
                }
                CounterValue(counter, model)
            }
        }
    }
    if (showEditor) CounterEditor(editing, { showEditor = false }, { counter ->
        showEditor = false
        deleting = counter
    }, model)
    deleting?.let { counter ->
        ConfirmDelete("¿Eliminar contador?", "También se eliminarán las notas de «${counter.name}».",
            { deleting = null }) { model.deleteCounter(counter.id); deleting = null }
    }
}

@Composable
private fun CounterValue(counter: Counter, model: CronosViewModel) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(onClick = { model.adjustCounter(counter.id, -1) }, enabled = counter.value > 0,
            modifier = Modifier.semantics { contentDescription = "Restar 1 a ${counter.name}" }) { Text("−1") }
        Text(counter.value.toString(), style = MaterialTheme.typography.headlineLarge)
        IncrementCounter(counter, model)
    }
}

@Composable
private fun IncrementCounter(counter: Counter, model: CronosViewModel) {
    TextButton(onClick = { model.adjustCounter(counter.id, 1) }, enabled = counter.value < Int.MAX_VALUE,
        modifier = Modifier.semantics { contentDescription = "Sumar 1 a ${counter.name}" }) { Text("+1") }
}

@Composable
fun CountersSummary(counters: List<Counter>, model: CronosViewModel, open: () -> Unit) {
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).clickable(onClick = open)) { SectionTitle("Contadores") }
            TextButton(onClick = open) { Text("Abrir") }
        }
        if (counters.isEmpty()) Muted("Crea un contador para empezar.")
        counters.take(3).forEach { counter ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Dot(counter.color)
                Text(counter.name, Modifier.weight(1f))
                Text(counter.value.toString())
                IncrementCounter(counter, model)
            }
        }
    }
}

@Composable
private fun CounterEditor(counter: Counter?, close: () -> Unit, delete: (Counter) -> Unit, model: CronosViewModel) {
    var name by remember { mutableStateOf(counter?.name.orEmpty()) }
    var value by remember { mutableStateOf((counter?.value ?: 0).toString()) }
    var color by remember { mutableLongStateOf(counter?.color ?: palette.first()) }
    val number = value.toIntOrNull()
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (counter == null) "Nuevo contador" else "Editar contador") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text("Nombre") }, singleLine = true)
                OutlinedTextField(value, { value = it }, label = { Text("Valor") }, singleLine = true,
                    isError = number == null || number < 0, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                ColorPicker(color) { color = it }
                if (counter != null) TextButton(onClick = { delete(counter) }) {
                    Text("Eliminar contador", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { model.saveCounter(counter?.id, name, checkNotNull(number), color); close() },
                enabled = name.isNotBlank() && number != null && number >= 0) { Text("Guardar") }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } },
    )
}

@Composable
fun CounterDetails(counter: Counter?, notes: List<CounterNote>, model: CronosViewModel, back: () -> Unit) {
    var editing by remember { mutableStateOf<CounterNote?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<CounterNote?>(null) }
    Page {
        PageHeading("CONTADORES  /  MINI NOTAS", counter?.name ?: "Contador", "Registro de notas") {
            TextButton(onClick = back) { Text("Volver") }
        }
        if (counter == null) {
            EmptyPanel("Este contador ya no existe.")
        } else {
            Panel { CounterValue(counter, model) }
            TextButton(onClick = { editing = null; showEditor = true }) {
                Icon(Icons.Default.Add, null)
                Text(" Nueva nota")
            }
            if (notes.isEmpty()) EmptyPanel("Todavía no hay notas en este contador.")
            notes.forEach { note ->
                Panel {
                    Text(note.text)
                    Muted(Instant.ofEpochMilli(note.createdAt).atZone(ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("d MMM yyyy · HH:mm", spanish)))
                    Row {
                        TextButton(onClick = { editing = note; showEditor = true }) { Text("Editar nota") }
                        TextButton(onClick = { deleting = note }) { Text("Eliminar nota") }
                    }
                }
            }
        }
    }
    if (showEditor && counter != null) NoteEditor(editing, { showEditor = false }) {
        model.saveCounterNote(counter.id, editing, it)
        showEditor = false
    }
    deleting?.let { note ->
        ConfirmDelete("¿Eliminar nota?", "No se puede deshacer.", { deleting = null }) {
            model.deleteCounterNote(note.id)
            deleting = null
        }
    }
}

@Composable
private fun NoteEditor(note: CounterNote?, close: () -> Unit, save: (String) -> Unit) {
    var text by remember { mutableStateOf(note?.text.orEmpty()) }
    AlertDialog(
        onDismissRequest = close,
        title = { Text(if (note == null) "Nueva nota" else "Editar nota") },
        text = {
            OutlinedTextField(text, { text = it }, label = { Text("Mini nota") },
                supportingText = { Text("${text.length}/$COUNTER_NOTE_LIMIT") },
                isError = text.length > COUNTER_NOTE_LIMIT)
        },
        confirmButton = {
            TextButton(onClick = { save(text) }, enabled = text.isNotBlank() && text.length <= COUNTER_NOTE_LIMIT) {
                Text("Guardar")
            }
        },
        dismissButton = { TextButton(onClick = close) { Text("Cancelar") } },
    )
}
