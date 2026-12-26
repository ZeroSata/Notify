package dev.notify.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.Lifecycle
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import dev.notify.app.data.Event
import dev.notify.app.domain.monday
import java.time.*

@Composable
fun CalendarPage(events: List<Event>, today: Long, write: Write) {
    var selected by rememberSaveable { mutableLongStateOf(today) }
    var creating by rememberSaveable { mutableStateOf(false) }
    val date = LocalDate.ofEpochDay(selected)
    val first = date.withDayOfMonth(1).toEpochDay()
    val start = monday(first)
    val dates = events.map { it.day }.toSet()
    Panel {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            IconButton(onClick = { selected = date.minusMonths(1).toEpochDay() }) { Symbol(Mark.Prev, "Предыдущий месяц") }
            Text(pretty(selected, "LLLL yyyy"), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { selected = date.plusMonths(1).toEpochDay() }) { Symbol(Mark.Next, "Следующий месяц") }
        }
        Row { weekdays.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { Hint(it) } } }
        for (week in start until first + date.lengthOfMonth() step 7) {
            Row {
                for (day in week..week + 6) {
                    val current = LocalDate.ofEpochDay(day)
                    val chosen = selected == day
                    val scheme = MaterialTheme.colorScheme
                    Box(Modifier.weight(1f).height(48.dp)

                        .clickable { selected = day }
                        .semantics { this.selected = chosen; contentDescription = pretty(day) + (if (day == today) ", сегодня" else "") + if (day in dates) ", есть события" else "" },
                        contentAlignment = Alignment.Center) {
                        val color = when {
                            chosen -> scheme.onPrimary
                            current.month != date.month -> scheme.outline
                                else -> scheme.onBackground
                        }
                        Box(Modifier.fillMaxWidth().aspectRatio(1f)
                            .background(if (chosen) scheme.primary else scheme.surface, CircleShape)
                            .then(if (!chosen && day == today) Modifier.border(1.dp, scheme.primary, CircleShape) else Modifier),
                            contentAlignment = Alignment.Center) {
                            Text(current.dayOfMonth.toString(), color = color)
                        }
                        if (day in dates) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 1.dp)
                            .size(4.dp).background(scheme.primary, CircleShape))
                    }
                }
            }
        }
    }
    Text("События · ${pretty(selected, "d MMMM")}", style = MaterialTheme.typography.titleMedium)
    if (selected !in dates) Text("Нет событий")
    events.filter { it.day == selected }.forEach { Text("• ${it.title}") }
    Button(onClick = { creating = true }, shape = MaterialTheme.shapes.small) { Symbol(Mark.Add, size = 20); Spacer(Modifier.width(8.dp)); Text("Событие") }
    if (creating) {
        var title by rememberSaveable { mutableStateOf("") }
        AlertDialog(onDismissRequest = { creating = false }, title = { Text("Событие · ${pretty(selected)}") },
            text = { Column {
                    OutlinedTextField(title, { title = it.take(100) }, label = { Text("Название") }, singleLine = true)
                    Text("Напоминания в 09:00 за три дня и в день события", style = MaterialTheme.typography.bodySmall)
            } },
            confirmButton = {
                Button(enabled = title.isNotBlank(), onClick = {
                    val event = Event(title = title.trim(), day = selected)
                    write { add(event) }
                    creating = false
            }) { Text("Сохранить") }
        }, dismissButton = { TextButton(onClick = { creating = false }) { Text("Отмена") } })
    }
}

@Composable
fun AnnualPrompt(events: List<Event>, today: Long, write: Write) {
    var opened by remember { mutableStateOf(LocalDateTime.now()) }
    var later by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        later = false
        opened = LocalDateTime.now()
    }
    val event = events.find { !it.answered && it.day <= today && LocalDate.ofEpochDay(it.day).atTime(9, 0) <= opened } ?: return
    if (later) return
    AlertDialog(onDismissRequest = { later = true },
        title = { Text("Повторить через год?") },
        text = { Text("${event.title} · ${pretty(event.day)}") },
        confirmButton = { Button(onClick = { write { answer(event.id, true) } }) { Text("Повторить") } },
        dismissButton = { TextButton(onClick = { write { answer(event.id, false) } }) { Text("Нет") } })
}
