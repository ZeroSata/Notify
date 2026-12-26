package dev.notify.app.ui

import android.os.Bundle
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.sp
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
    override fun onResume() {
        super.onResume()
        Alarms.refresh(this)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val prefs = getSharedPreferences("settings", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT >= 33 && !prefs.contains("asked")) {
            prefs.edit { putBoolean("asked", true) }
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        }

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
            Graphite(night, primary) {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(settings || tab != 0) { if (settings) settings = false else tab = 0 }
                state?.let { AnnualPrompt(it.events, day, write) }
                var editing by rememberSaveable { mutableStateOf<Long?>(null) }
                if (editing != null) state?.let { data ->
                    Editor(data.histories.find { it.goal.id == editing }, day, { editing = null }) { goal, rule ->
                        write { save(goal, rule) }
                    }
                }
                Scaffold(topBar = {
                        Row(Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 8.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(if (settings) "Настройки" else tabs[tab], style = MaterialTheme.typography.headlineMedium)
                                if (!settings && tab == 0) Hint(pretty(day, "EEEE, d MMMM"))
                        }
                            if (settings) TextButton(onClick = { settings = false }) { Text("Готово") }
                            else IconButton(onClick = { settings = true }) { Symbol(Mark.Settings, "Настройки") }
                    }
                }, floatingActionButton = {
                        if (tab == 1 && !settings && state?.goals?.isNotEmpty() == true) {
                            FloatingActionButton(onClick = { editing = 0 }, containerColor = primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary) { Symbol(Mark.Add, "Новая цель") }
                    }
                }, bottomBar = {
                        if (!settings) NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            tabs.forEachIndexed { index, label ->
                                NavigationBarItem(tab == index, { tab = index },
                                colors = NavigationBarItemDefaults.colors(selectedTextColor = primary),
                                icon = { Symbol(listOf(Mark.Today, Mark.Goals, Mark.Month, Mark.Stats)[index]) },
                                label = { Text(label, maxLines = 1, fontSize = 12.sp, letterSpacing = 0.sp) })
                        }
                    }
                }) { padding ->
                    key(tab, settings, day) {
                        Column(Modifier.padding(padding).fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (settings) {
                                Text("Оформление", style = MaterialTheme.typography.titleLarge)
                                Panel {
                                    Choices("Тема", listOf("Как на телефоне", "Светлая", "Тёмная"), theme) {
                                        theme = it
                                        prefs.edit { putInt("theme", it) }
                                    }
                                    Choices("Акцент", colors, accent, if (night) dark else light) {
                                        accent = it
                                        prefs.edit { putInt("accent", it) }
                                    }
                                }
                                Text("Напоминания", style = MaterialTheme.typography.titleLarge)
                                Panel {
                                    var quiet by remember { mutableStateOf(quiet()) }
                                    fun updateHours(start: Int, end: Int) {
                                        prefs.edit { putInt("from", start).putInt("until", end) }
                                        quiet = quiet()
                                        Alarms.refresh(this@MainActivity)
                                    }
                                    Text("Тихие часы для целей", style = MaterialTheme.typography.titleMedium)
                                    Hint("Одинаковое время отключает тихие часы")
                                    Row {
                                        TimeButton("С", quiet.start) { updateHours(it, quiet.end) }
                                        TimeButton("До", quiet.end) { updateHours(quiet.start, it) }
                                    }
                                    TestReminder()
                                }
                                Text("Системные разрешения", style = MaterialTheme.typography.titleLarge)
                                Panel { ReminderSettings() }
                            } else state?.let { data ->
                                if (tab == 2) CalendarPage(data.events, day, write)
                                    else Goals(tab, data.histories, day, write) { editing = it }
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
fun Choices(label: String, items: List<String>, selected: Int, swatches: List<Long>? = null, choose: (Int) -> Unit) {
    Text(label, style = MaterialTheme.typography.titleMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEachIndexed { i, name ->
            FilterChip(selected == i, { choose(i) }, label = { Text(name) },
                leadingIcon = if (swatches == null && selected != i) null else ({
                    if (swatches != null) Box(Modifier.size(16.dp).background(Color(swatches[i]), CircleShape),
                    contentAlignment = Alignment.Center) {
                        if (selected == i) Symbol(Mark.Check, size = 12, tint = MaterialTheme.colorScheme.onPrimary)
                } else Symbol(Mark.Check, size = 16)
            }))
        }
    }
}
