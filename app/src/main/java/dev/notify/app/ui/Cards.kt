package dev.notify.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.notify.app.data.Store
import dev.notify.app.domain.*
import java.time.*
import androidx.compose.ui.platform.LocalContext
import dev.notify.app.notifications.quiet
import kotlinx.coroutines.delay

typealias Write = (Store.() -> Unit) -> Unit

@Composable
fun Goals(tab: Int, histories: List<History>, day: Long, write: Write) {
    var editing by remember { mutableStateOf<Long?>(null) }
    val visible = if (tab == 0) histories.filter { it.planned(day) } else histories
    if (tab == 0) {
        Text("${LocalDate.ofEpochDay(day)}   ·   Выполнено ${visible.count { it.status(day, day) == Status.DONE }} из ${visible.size}")
    }
    if (tab == 1 || visible.isEmpty()) Button(onClick = { editing = 0 }) { Text("+ Новая цель") }
    if (visible.isEmpty()) Text(if (tab == 0) "На сегодня целей нет" else "Пока нет целей")
    visible.forEach { h ->
        key(h.goal.id) { GoalCard(h, day, tab == 3, write) { editing = h.goal.id } }
    }
    if (editing != null) Editor(histories.find { it.goal.id == editing }, day, { editing = null }) { goal, rule ->
        write { save(goal, rule) }
    }
}

@Composable
private fun GoalCard(h: History, day: Long, stats: Boolean, write: Write, edit: () -> Unit) {
    val g = h.goal
    val active = h.planned(day)
    val status = h.status(day, day)
    val done = status == Status.DONE
    val records = h.entries(day)
    val progress = h.progress(day)
    var details by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(g.title, style = MaterialTheme.typography.titleMedium)
                    Text(if (g.weekly) "До воскресенья · ${LocalDate.ofEpochDay(h.sunday)}"
                        else "${periods[h.rule(day)?.step ?: 1]} · Серия ${h.streak(day)}",
                        style = MaterialTheme.typography.bodyMedium)
                    Text(if (active || g.weekly) status.label else "Сегодня вне расписания", color = MaterialTheme.colorScheme.primary)
                }
                if (!stats && active && status != Status.SKIP) {
                    if (g.minutes == 0) Checkbox(done, {
                        write { mark(g.id, day, 1, records.firstOrNull()?.id ?: 0) }
                    }, Modifier.semantics { contentDescription = g.title; stateDescription = status.label })
                    else if (!done) FilledTonalButton(onClick = { adding = true }) { Text("+ Мин") }
                }
            }
            if (g.minutes > 0 && (active || g.weekly)) {
                LinearProgressIndicator(progress = { progress.toFloat() / g.minutes }, modifier = Modifier.fillMaxWidth())
                Text("$progress из ${g.minutes} мин")
            }
            if (!stats && g.first >= 0) {
                val now by produceState(System.currentTimeMillis()) {
                    while (true) { delay(30000); value = System.currentTimeMillis() }
                }
                val zone = ZoneId.systemDefault()
                h.next(now, LocalContext.current.quiet(), zone)?.let {
                    val time = Instant.ofEpochMilli(it).atZone(zone)
                    val date = if (time.toLocalDate().toEpochDay() == day) "" else "${time.toLocalDate()} "
                    Text("Напоминание · $date${time.toLocalTime()}")
                }
            }
            if (stats && !g.weekly) {
                val counts = h.days(day).groupingBy { h.status(it, day) }.eachCount()
                for (s in listOf(Status.DONE, Status.SKIP, Status.MISSED)) Text("${s.label} · ${counts[s] ?: 0}")
            }
            TextButton(onClick = { details = !details }) { Text(if (details) "Свернуть" else "Подробнее и история") }
            if (details) {
                if (!stats) {
                    TextButton(onClick = edit) { Text("Изменить цель") }
                    if (h.canSkip(day)) TextButton(onClick = { write { mark(g.id, day, -1) } }) { Text("Пропустить сегодня") }
                    if (active) records.forEach { e ->
                        val label = when {
                            e.value < 0 -> "пропуск"
                            g.minutes == 0 -> "отметку"
                            else -> "${e.value} мин"
                        }
                        TextButton(onClick = { write { mark(g.id, day, 0, e.id) } }) { Text("Отменить $label") }
                    }
                }
                if (!g.weekly) h.days(day).asReversed().forEach { date ->
                    Text("${LocalDate.ofEpochDay(date)} · ${h.status(date, day).label}" +
                        if (g.minutes > 0) " · ${h.progress(date)} мин" else "")
                }
            }
        }
    }
    if (adding) {
        var input by remember { mutableStateOf("") }
        val value = input.toIntOrNull() ?: 0
        val left = g.minutes - progress
        AlertDialog(onDismissRequest = { adding = false }, title = { Text(g.title) },
            text = { OutlinedTextField(input, { input = it.filter(Char::isDigit).take(5) }, label = { Text("Минут • от 1 до $left") }) },
            confirmButton = {
                Button(enabled = value in 1..left, onClick = {
                    write { mark(g.id, day, value) }
                    adding = false
                }) { Text("Добавить") }
            }, dismissButton = { TextButton(onClick = { adding = false }) { Text("Отмена") } })
    }
}
