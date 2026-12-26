package dev.notify.app.ui

import android.os.Bundle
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
                db.queryExecutor.execute { operation(db.store()) }
            }
            var theme by remember { mutableIntStateOf(prefs.getInt("theme", 0)) }
            var accent by remember { mutableIntStateOf(prefs.getInt("accent", 0)) }
            val night = theme == 2 || theme == 0 && isSystemInDarkTheme()
            val primary = Color((if (night) dark else light)[accent])
            val scheme = if (night) darkColorScheme(background = Color(0xFF121416), surface = Color(0xFF191B1D))
                else lightColorScheme(background = Color(0xFFF5F6F7), surface = Color.White)
            MaterialTheme(colorScheme = scheme.copy(primary = primary, onPrimary = if (night) Color.Black else Color.White,
                secondaryContainer = primary.copy(alpha = .16f), onSecondaryContainer = primary)) {
                var tab by rememberSaveable { mutableIntStateOf(0) }
                var settings by rememberSaveable { mutableStateOf(false) }
                BackHandler(settings || tab != 0) { if (settings) settings = false else tab = 0 }
                Scaffold(topBar = {
                    TopAppBar(title = { Text(if (settings) "Настройки" else tabs[tab]) }, actions = {
                        TextButton(onClick = { settings = !settings }) { Text(if (settings) "Готово" else "Настройки") }
                    })
                }, bottomBar = {
                    if (!settings) NavigationBar {
                        tabs.forEachIndexed { index, label ->
                            NavigationBarItem(tab == index, { tab = index },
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
                                    prefs.edit().putInt("theme", it).apply()
                                }
                                Choices("Акцент", colors, accent) {
                                    accent = it
                                    prefs.edit().putInt("accent", it).apply()
                                }
                            } else state?.let { data ->
                                if (tab == 2) Text("Событий нет")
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
