package com.fabricioarce.cronos

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle

private fun DayOfWeek.label() = getDisplayName(TextStyle.FULL, spanish).replaceFirstChar { it.titlecase(spanish) }

private fun AppTheme.label() = when (this) {
    AppTheme.SYSTEM -> "Del sistema"
    AppTheme.LIGHT -> "Claro"
    AppTheme.DARK -> "Oscuro"
}

@Composable
private fun SwitchRow(name: String, detail: String, enabled: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(name)
            Muted(detail)
        }
        Switch(checked = enabled, onCheckedChange = change)
    }
}

@Composable
fun Settings(document: Backup, model: CronosViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val preferences = document.preferences
    var notificationPermission by remember(context) { mutableStateOf(hasTimerNotificationPermission(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        notificationPermission = hasTimerNotificationPermission(context)
    }
    var editing by remember { mutableStateOf<Category?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf<Category?>(null) }
    var incoming by rememberSaveable { mutableStateOf<Uri?>(null) }
    var singleTimerConfirmation by rememberSaveable { mutableStateOf(false) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FileFormat.CSV.mime)) {
        if (it != null) model.export(it, FileFormat.CSV)
    }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(FileFormat.JSON.mime)) {
        if (it != null) model.export(it, FileFormat.JSON)
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { incoming = it }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notificationPermission = granted
        model.preferences { it.copy(notification = granted) }
        if (granted && preferences.notification) updateTimerNotification(context, document)
    }
    Page {
        PageHeading("PREFERENCIAS  /  CRONOS", "Ajustes", "Tu tiempo, a tu manera.") {
            FilledTonalIconButton(onClick = back) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver") }
        }
        Panel {
            SectionTitle("General")
            Choice(DayOfWeek.entries, "Inicio de semana", document.weekStart().label(), { it.label() }) { day ->
                model.preferences { it.copy(weekStart = day.value) }
            }
            Choice(AppTheme.entries, "Tema", preferences.theme.label(), { it.label() }) { theme ->
                model.preferences { it.copy(theme = theme) }
            }
            SwitchRow("Cronómetros simultáneos", "Permite registrar varias actividades a la vez.", preferences.concurrent) { enabled ->
                if (!enabled && document.sessions.count { it.endTime == null } > 1) singleTimerConfirmation = true
                else model.preferences { it.copy(concurrent = enabled) }
            }
            val notificationDetail = if (notificationPermission) "Muestra un aviso opcional mientras registras tiempo."
                else "Se necesita permiso para mostrar notificaciones."
            SwitchRow("Aviso de cronómetro", notificationDetail, preferences.notification && notificationPermission) { enabled ->
                if (enabled && !hasTimerNotificationPermission(context)) permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                else model.preferences { it.copy(notification = enabled) }
            }
        }
        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                SectionTitle("Categorías")
                IconButton(onClick = { editing = null; showEditor = true }) {
                    Icon(Icons.Default.Add, "Añadir categoría")
                }
            }
            if (document.categories.isEmpty()) Muted("Agrupa tus actividades creando una categoría.")
            document.categories.forEach { category ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Dot(category.color)
                    Text(category.name, Modifier.weight(1f))
                    IconButton(onClick = { editing = category; showEditor = true }) {
                        Icon(Icons.Default.Edit, "Editar ${category.name}")
                    }
                    IconButton(onClick = { deleting = category }) {
                        Icon(Icons.Default.Delete, "Eliminar ${category.name}")
                    }
                }
            }
        }
        Panel {
            SectionTitle("Datos locales")
            Muted("El CSV contiene el historial. La copia JSON guarda todos los datos, incluidos los contadores y sus notas.")
            OutlinedButton(onClick = { csv.launch("cronos-${LocalDate.now()}.csv") }) { Text("Exportar CSV") }
            OutlinedButton(onClick = { json.launch("cronos-copia-${LocalDate.now()}.json") }) { Text("Exportar copia JSON") }
            OutlinedButton(onClick = { restore.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }) {
                Text("Restaurar copia JSON")
            }
        }
        if (BuildConfig.DEBUG && document.activities.isEmpty() && document.categories.isEmpty()) {
            Panel {
                SectionTitle("Demostración")
                Muted("Añade datos ficticios a una instalación vacía. Solo en la compilación de depuración.")
                OutlinedButton(onClick = model::seedDemo) { Text("Cargar datos de ejemplo") }
            }
        }
    }
    if (showEditor) CategoryEditor(editing, { showEditor = false }, model)
    deleting?.let { category ->
        ConfirmDelete("¿Eliminar categoría?", "Sus actividades quedarán sin categoría, pero conservarán sus sesiones.",
            { deleting = null }) {
            model.deleteCategory(category.id)
            deleting = null
        }
    }
    incoming?.let { uri ->
        AlertDialog(
            onDismissRequest = { incoming = null },
            title = { Text("¿Restaurar copia?") },
            text = { Text("La copia reemplazará todos los datos locales, incluidos los contadores y sus notas.") },
            confirmButton = { TextButton(onClick = { incoming = null; model.restore(uri) }) { Text("Restaurar") } },
            dismissButton = { TextButton(onClick = { incoming = null }) { Text("Cancelar") } },
        )
    }
    if (singleTimerConfirmation) AlertDialog(
        onDismissRequest = { singleTimerConfirmation = false },
        title = { Text("¿Usar un solo cronómetro?") },
        text = { Text("Los cronómetros anteriores se detendrán y se conservará el más reciente.") },
        confirmButton = {
            TextButton(onClick = {
                singleTimerConfirmation = false
                model.preferences { it.copy(concurrent = false) }
            }) { Text("Continuar") }
        },
        dismissButton = { TextButton(onClick = { singleTimerConfirmation = false }) { Text("Cancelar") } },
    )
}
