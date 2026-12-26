package dev.notify.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import dev.notify.app.domain.monday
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
fun Goals(tab: Int, histories: List<History>, day: Long, write: Write, edit: (Long) -> Unit) {
    val visible = if (tab == 0) histories.filter { it.planned(day) } else histories
    if (visible.isEmpty()) {
        val title = when (tab) {
            0 -> "На сегодня целей нет"
            1 -> "Пока нет целей"
                else -> "Пока нет статистики"
        }
        EmptyPage(title, if (histories.isEmpty()) "Добавьте свою первую цель" else "Можно запланировать новую цель") { edit(0) }
        return
    }
    if (tab == 0) {
        val count = visible.count { it.status(day, day) == Status.DONE }
        Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                Text("Выполнено", style = MaterialTheme.typography.titleMedium)
                Text("$count из ${visible.size}", style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary)
            }
            Progress(count.toFloat() / visible.size)
        }
    }
    val sections = if (tab == 1) visible.groupBy { it.goal.weekly }.toSortedMap() else mapOf(false to visible)
    sections.forEach { (weekly, goals) ->
        if (tab == 1) Text(if (weekly) "На неделю" else "Регулярные", style = MaterialTheme.typography.titleLarge)
        goals.forEach { h ->
            key(h.goal.id) { GoalCard(h, day, tab == 3, write) { edit(h.goal.id) } }
        }
    }
    if (tab == 1) Spacer(Modifier.height(72.dp))
}

@Composable
private fun Week(h: History, day: Long) {
    val c = MaterialTheme.colorScheme
    val start = monday(day)
    Row(Modifier.fillMaxWidth()) {
        weekdays.forEachIndexed { index, label ->
            val date = start + index
            val state = if (!h.planned(date) || date > day) null else h.status(date, day)
            val color = if (state == Status.DONE) c.primary else c.surface
            val edge = when {
                state == Status.DONE || date == day -> c.primary
                state == Status.SKIP || state == Status.MISSED -> c.onSurfaceVariant
                    else -> c.outlineVariant
            }
            Column(Modifier.weight(1f).clearAndSetSemantics {
                    contentDescription = pretty(date) + ", " + (state?.label ?: if (h.planned(date)) "Запланировано" else "Вне расписания")
            }, horizontalAlignment = Alignment.CenterHorizontally) {
                Hint(label)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.size(24.dp).background(color, CircleShape).border(1.dp, edge, CircleShape),
                    contentAlignment = Alignment.Center) {
                    when (state) {
                        Status.DONE -> Symbol(Mark.Check, size = 16, tint = c.onPrimary)
                        Status.SKIP -> Text("–")
                        Status.MISSED -> Text("×")
                            else -> if (h.planned(date)) Box(Modifier.size(5.dp).background(edge, CircleShape))
                    }
                }
            }
        }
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
    val c = MaterialTheme.colorScheme
    val surface by animateColorAsState(if (done && !stats) c.surface.copy(alpha = .64f) else c.surface, tween(150))
    Surface(onClick = { details = !details }, color = surface, contentColor = c.onSurface,
        shape = MaterialTheme.shapes.medium, modifier = Modifier.fillMaxWidth().semantics {
            stateDescription = if (details) "Подробности открыты" else "Показать подробности"
    }) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.title, style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f, fill = false),
                            color = if (done && !stats) c.onSurfaceVariant else c.onSurface)
                        Symbol(if (details) Mark.Up else Mark.Down, size = 16, tint = c.onSurfaceVariant)
                    }
                    Hint(if (g.weekly) "До воскресенья · ${pretty(h.sunday, "d MMMM")}"
                        else "${periods[h.rule(day)?.step ?: 1]} · Серия ${h.streak(day)}")
                    Text(if (active || g.weekly) status.label else "Сегодня вне расписания", style = MaterialTheme.typography.bodySmall, color = if (done) c.primary else c.onSurfaceVariant)
                }
                if (!stats && active && status != Status.SKIP) {
                    if (g.minutes == 0) Checkbox(done, {
                            write { mark(g.id, day, 1, records.firstOrNull()?.id ?: 0) }
                    }, Modifier.semantics { contentDescription = g.title; stateDescription = status.label })
                        else if (!done) FilledTonalIconButton(onClick = { adding = true }) { Symbol(Mark.Add, "Добавить минуты") }
                }
            }
            if (g.minutes > 0 && (active || g.weekly)) {
                Progress(progress.toFloat() / g.minutes)
                Hint("$progress из ${g.minutes} мин")
            }
            if (!stats && g.first >= 0) {
                val now by produceState(System.currentTimeMillis()) {
                    while (true) { delay(30000); value = System.currentTimeMillis() }
                }
                val zone = ZoneId.systemDefault()
                h.next(now, LocalContext.current.quiet(), zone)?.let {
                    val time = Instant.ofEpochMilli(it).atZone(zone)
                    val date = if (time.toLocalDate().toEpochDay() == day) "" else "${pretty(time.toLocalDate().toEpochDay(), "d MMM")} "
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Symbol(Mark.Clock, size = 16, tint = c.onSurfaceVariant)
                        Hint("Напоминание · $date${time.toLocalTime()}")
                    }
                }
            }
            if (stats && !g.weekly) {
                Week(h, day)
                HorizontalDivider()
                val counts = h.days(day).groupingBy { h.status(it, day) }.eachCount()
                for (s in listOf(Status.DONE, Status.SKIP, Status.MISSED)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        Hint(s.label)
                        Text("${counts[s] ?: 0}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            AnimatedVisibility(details, enter = fadeIn(tween(200)) + expandVertically(tween(200)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(200))) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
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
                        Text("${pretty(date)} · ${h.status(date, day).label}" +
                            if (g.minutes > 0) " · ${h.progress(date)} мин" else "")
                    }
                    if (g.weekly && !active) Hint("Неделя завершена")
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
