package dev.notify.app.ui

import android.os.Bundle
import androidx.core.content.edit
import androidx.core.view.WindowCompat
import android.os.Build
import dev.notify.app.notifications.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.notify.app.data.NotifyDb
import java.time.LocalDate
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val tabs = listOf("Сегодня", "Цели", "Календарь", "Статистика")
private val colors = listOf("Серый", "Зелёный", "Синий", "Красный", "Жёлтый")
private val light = listOf(0xFF49525C, 0xFF126644, 0xFF2058AE, 0xFFA42B37, 0xFF775600)
private val dark = listOf(0xFFC6CFD9, 0xFF7EDBAD, 0xFFA5C8FF, 0xFFFFADB3, 0xFFFFD65B)

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.contains("asked")) {
            prefs.edit { putBoolean("asked", true) }
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Alarms.refresh(this)
        val db = NotifyDb.get(this)
        val snapshots = db.invalidationTracker.createFlow("Goal", "Schedule", "Entry", "Event")
            .map { db.store().read() }.flowOn(Dispatchers.IO)
        val days = flow {
            while (true) {
                emit(LocalDate.now().toEpochDay())
                delay(15000)
            }
        }
        setContent {
            val state by snapshots.collectAsStateWithLifecycle(null)
            val day by days.collectAsStateWithLifecycle(LocalDate.now().toEpochDay())
            val write: Write = { operation ->
                Alarms.refresh(this, change = operation)
            }
            var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            var accent by remember { mutableIntStateOf(prefs.getInt("accent", 0)) }
            val night = theme == 2 || theme == 0 && isSystemInDarkTheme()
            SideEffect {
                val bars = WindowCompat.getInsetsController(window, window.decorView)
                bars.isAppearanceLightStatusBars = !night
                bars.isAppearanceLightNavigationBars = !night
            }
            val primary = Color((if (night) dark else light)[accent])
            val scheme = if (night) darkColorScheme(background = Color(0xFF121416), surface = Color(0xFF191B1D))
                else lightColorScheme(background = Color(0xFFF5F6F7), surface = Color.White)
            MaterialTheme(colorScheme = scheme.copy(primary = primary, onPrimary = if (night) Color.Black else Color.White,
                secondaryContainer = primary.copy(alpha = .16f), onSecondaryContainer = primary,
                surfaceContainer = scheme.background, surfaceContainerLow = scheme.surface)) {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(settings || tab != 0) { if (settings) settings = false else tab = 0 }
                state?.let { AnnualPrompt(it.events, day, write) }
                Scaffold(topBar = {
                    TopAppBar(title = { Text(if (settings) "Настройки" else tabs[tab]) }, actions = {
                        TextButton(onClick = { settings = !settings }) { Text(if (settings) "Готово" else "Настройки") }
                    })
                }, bottomBar = {
                    if (!settings) NavigationBar {
                        tabs.forEachIndexed { index, label ->
                            NavigationBarItem(tab == index, { tab = index },
                                colors = NavigationBarItemDefaults.colors(selectedTextColor = primary),
                                icon = { Text(listOf("✓", "◎", "▦", "▥")[index], style = MaterialTheme.typography.titleLarge) },
                                label = { Text(label, maxLines = 1) })
                        }
                    }
                }) { padding ->
                    key(tab, settings, day) {
                        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (settings) {
                                Choices("Тема", listOf("Как на телефоне", "Светлая", "Тёмная"), theme) {
                                    theme = it
                                    prefs.edit { putInt("theme", it) }
                                }
                                Choices("Акцент", colors, accent) {
                                    accent = it
                                    prefs.edit { putInt("accent", it) }
                                }
                                var quiet by remember { mutableStateOf(quiet()) }
                                fun updateHours(start: Int, end: Int) {
                                    prefs.edit { putInt("from", start).putInt("until", end) }
                                    quiet = quiet()
                                    Alarms.refresh(this@MainActivity)
                                }
                                Text("Тихие часы для целей", style = MaterialTheme.typography.titleMedium)
                                Text("Одинаковое время отключает тихие часы")
                                TimeButton("С", quiet.start) { updateHours(it, quiet.end) }
                                TimeButton("До", quiet.end) { updateHours(quiet.start, it) }
                                if (Build.VERSION.SDK_INT >= 33) TextButton(onClick = {
                                    requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
                                }) { Text("Разрешить уведомления") }
                            } else state?.let { data ->
                                if (tab == 2) CalendarPage(data.events, day, write)
                                else Goals(tab, data.histories, day, write)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(label: String, items: List<String>, selected: Int, choose: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEachIndexed { i, name ->
            FilterChip(selected == i, { choose(i) }, { Text(if (selected == i) "✓ $name" else name) })
        }
    }
}
