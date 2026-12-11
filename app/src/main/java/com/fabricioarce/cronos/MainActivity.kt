package com.fabricioarce.cronos

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import java.time.ZoneId
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: CronosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Cronos(model) }
    }
}

private val barChart = ImageVector.Builder("BarChart", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(4f, 13f)
        horizontalLineTo(8f)
        verticalLineTo(20f)
        horizontalLineTo(4f)
        close()
        moveTo(10f, 4f)
        horizontalLineTo(14f)
        verticalLineTo(20f)
        horizontalLineTo(10f)
        close()
        moveTo(16f, 9f)
        horizontalLineTo(20f)
        verticalLineTo(20f)
        horizontalLineTo(16f)
        close()
    }
}.build()

internal val counterIcon = ImageVector.Builder("Counter", 24.dp, 24.dp, 24f, 24f).apply {
    path(fill = SolidColor(Color.Black)) {
        moveTo(5f, 5f); horizontalLineTo(19f); verticalLineTo(7f); horizontalLineTo(5f); close()
        moveTo(5f, 11f); horizontalLineTo(19f); verticalLineTo(13f); horizontalLineTo(5f); close()
        moveTo(8f, 2f); horizontalLineTo(10f); verticalLineTo(16f); horizontalLineTo(8f); close()
        moveTo(14f, 2f); horizontalLineTo(16f); verticalLineTo(16f); horizontalLineTo(14f); close()
        moveTo(5f, 19f); horizontalLineTo(19f); verticalLineTo(21f); horizontalLineTo(5f); close()
    }
}.build()

private const val COUNTERS = "counters"
private const val COUNTER_DETAILS = "counter/{id}"

private enum class Screen(val label: String, val icon: ImageVector) {
    HOME("Inicio", Icons.Default.Home),
    STATS("Estadísticas", barChart),
    CALENDAR("Calendario", Icons.Default.DateRange),
    GOALS("Metas", Icons.Default.Star),
    SESSIONS("Sesiones", Icons.Default.List),
    SETTINGS("Ajustes", Icons.Default.Settings),
}

private val bottomTabs = Screen.entries.filter { it != Screen.SETTINGS }

private val light = lightColorScheme(
    primary = Color(0xFF246850), onPrimary = Color.White,
    primaryContainer = Color(0xFFCCEFDB), onPrimaryContainer = Color(0xFF143D31),
    secondary = Color(0xFF4F655B), secondaryContainer = Color(0xFFDFEBE2),
    background = Color(0xFFF5F7F3), surface = Color(0xFFFCFDF9),
    surfaceContainer = Color(0xFFEAF0EA), surfaceVariant = Color(0xFFE5EDE6),
    onSurface = Color(0xFF14261E), onSurfaceVariant = Color(0xFF475A50),
    outlineVariant = Color(0xFFCFD9D0),
)
private val dark = darkColorScheme(
    primary = Color(0xFF9AD9B5), onPrimary = Color(0xFF103C2B),
    primaryContainer = Color(0xFF204B3A), onPrimaryContainer = Color(0xFFD3ECDD),
    secondary = Color(0xFFB6CCBF), secondaryContainer = Color(0xFF2B4237),
    background = Color(0xFF101A15), surface = Color(0xFF17231D),
    surfaceContainer = Color(0xFF1B2B23), surfaceVariant = Color(0xFF2B3C32),
    onSurface = Color(0xFFDBE9DF), onSurfaceVariant = Color(0xFFBDCCC2),
    outlineVariant = Color(0xFF3B4D42),
)

@Composable
private fun Cronos(model: CronosViewModel) {
    val value by model.document.collectAsStateWithLifecycle()
    val document = value
    val useDark = when (document?.preferences?.theme) {
        AppTheme.DARK -> true
        AppTheme.LIGHT -> false
        else -> isSystemInDarkTheme()
    }
    val window = LocalActivity.current?.window
    LaunchedEffect(window, useDark) {
        if (window != null) {
            WindowCompat.getInsetsController(window, window.decorView).apply {
                isAppearanceLightStatusBars = !useDark
                isAppearanceLightNavigationBars = !useDark
            }
        }
    }
    val notifications = remember { SnackbarHostState() }
    LaunchedEffect(model) { model.notices.collect { notifications.showSnackbar(it) } }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    MaterialTheme(colorScheme = if (useDark) dark else light) {
        if (document == null) {
            Scaffold { padding ->
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            return@MaterialTheme
        }
        val nav = rememberNavController()
        val current by nav.currentBackStackEntryAsState()
        Scaffold(
            snackbarHost = { SnackbarHost(notifications) },
            bottomBar = {
                NavigationBar {
                    bottomTabs.forEach { screen ->
                        NavigationBarItem(
                            selected = current?.destination?.route == screen.name,
                            onClick = {
                                val from = nav.currentDestination?.route
                                nav.navigate(screen.name) {
                                    popUpTo(Screen.HOME.name) { saveState = bottomTabs.any { it.name == from } }
                                    launchSingleTop = true
                                    restoreState = screen != Screen.HOME
                                }
                            },
                            icon = { Icon(screen.icon, contentDescription = null) },
                            label = { Text(screen.label) },
                        )
                    }
                }
            },
        ) { padding ->
            val stats = TimeStats(ZoneId.systemDefault(), now, document.pausesBySession)
            NavHost(nav, Screen.HOME.name, Modifier.padding(padding)) {
                composable(Screen.HOME.name) {
                    Dashboard(document, stats, now, model,
                        openSettings = { nav.navigate(Screen.SETTINGS.name) { launchSingleTop = true } },
                        openCounters = { nav.navigate(COUNTERS) { launchSingleTop = true } })
                }
                composable(Screen.STATS.name) { Statistics(document, stats) }
                composable(Screen.CALENDAR.name) { CalendarScreen(document, stats) }
                composable(Screen.GOALS.name) { Goals(document, stats) }
                composable(Screen.SESSIONS.name) { Sessions(document, now, model) }
                composable(Screen.SETTINGS.name) { Settings(document, model) { nav.popBackStack() } }
                composable(COUNTERS) {
                    Counters(document, model, { id -> nav.navigate("counter/${android.net.Uri.encode(id)}") }) {
                        nav.popBackStack()
                    }
                }
                composable(COUNTER_DETAILS) { entry ->
                    val id = entry.arguments?.getString("id")
                    CounterDetails(document.counters.firstOrNull { it.id == id },
                        document.counterNotes.filter { it.counterId == id }, model) { nav.popBackStack() }
                }
            }
        }
    }
}
