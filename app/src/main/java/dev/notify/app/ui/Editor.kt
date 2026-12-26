package dev.notify.app.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.notify.app.domain.*
import java.time.LocalDate
import java.time.LocalTime

val periods = listOf("По дням недели", "Каждый день", "Каждые 2 дня", "Каждые 3 дня")
val weekdays = listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")

@Composable
fun TimeButton(label: String, minutes: Int, change: (Int) -> Unit) {
    val context = LocalContext.current
    TextButton(onClick = {
        TimePickerDialog(context, { _, h, m -> change(h * 60 + m) }, minutes / 60, minutes % 60, true).show()
    }) { Text("$label  ${LocalTime.ofSecondOfDay(minutes * 60L)}") }
}

@Composable
fun Editor(old: History?, today: Long, close: () -> Unit, save: (Goal, Schedule) -> Unit) {
    val g = old?.goal ?: Goal(title = "", created = today, weekly = false, minutes = 0)
    val r = old?.rule(today + 1) ?: Schedule(g.id, today, today)
    var title by remember { mutableStateOf(g.title) }
    var weekly by remember { mutableStateOf(g.weekly) }
    var unit by remember { mutableIntStateOf(if (g.minutes == 0) 0 else 1) }
    var target by remember { mutableStateOf(g.minutes.takeIf { it > 0 }?.toString() ?: "") }
    var start by remember { mutableStateOf(LocalDate.ofEpochDay(r.start)) }
    var step by remember { mutableIntStateOf(r.step) }
    var mask by remember { mutableIntStateOf(r.mask) }
    var skips by remember { mutableIntStateOf(r.skips) }
    var enabled by remember { mutableStateOf(g.first >= 0) }
    var first by remember { mutableIntStateOf(g.first.takeIf { it >= 0 } ?: 540) }
    var repeat by remember { mutableStateOf(g.interval.toString()) }
    val context = LocalContext.current
    val minutes = if (unit == 0) 0 else (target.toIntOrNull()?.takeIf { it in 1..10080 } ?: 0) * if (unit == 2) 60 else 1
    val interval = repeat.toIntOrNull() ?: 0
    val valid = title.isNotBlank() && (weekly || step != 0 || mask != 0) &&
        (unit == 0 || minutes in 1..(if (weekly) 10080 else 1440)) && (!enabled || interval in 1..1440)

    AlertDialog(onDismissRequest = close, title = { Text(if (old == null) "Новая цель" else "Изменить цель") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(title, { title = it.take(100) }, label = { Text("Название") }, singleLine = true)
                if (old == null) {
                    Choices("Период", listOf("Регулярно", "До воскресенья"), if (weekly) 1 else 0) { weekly = it == 1 }
                    Choices("Отметка", listOf("Галочка", "Минуты", "Часы"), unit) { unit = it }
                    if (unit != 0) OutlinedTextField(target, { target = it.filter(Char::isDigit).take(5) },
                        label = { Text(if (unit == 1) "Минут" else "Часов") })
                }
                if (!weekly) {
                    if (old != null) Text("Новое расписание действует с завтра")
                    Choices("Расписание", periods, step) { step = it }
                    if (step == 0) {
                        weekdays.chunked(4).forEachIndexed { row, names ->
                            Row {
                                names.forEachIndexed { col, name ->
                                    val bit = 1 shl (row * 4 + col)
                                    FilterChip(mask and bit != 0, { mask = mask xor bit }, { Text(name) })
                                }
                            }
                        }
                    }
                    TextButton(onClick = {
                        DatePickerDialog(context, { _, y, m, d -> start = LocalDate.of(y, m + 1, d) },
                            start.year, start.monthValue - 1, start.dayOfMonth).show()
                    }) { Text("Начало  $start") }
                    Choices("Пропусков в неделю", (0..7).map { it.toString() }, skips) { skips = it }
                }
                Row { Checkbox(enabled, { enabled = it }); Text("Напоминания", Modifier.padding(top = 12.dp)) }
                if (enabled) {
                    TimeButton("Первое", first) { first = it }
                    OutlinedTextField(repeat, { repeat = it.filter(Char::isDigit).take(4) },
                        label = { Text("Интервал, мин (1–1440)") })
                }
            }
        }, confirmButton = {
            Button(enabled = valid, onClick = {
                save(g.copy(title = title.trim(), weekly = weekly, minutes = minutes,
                    first = if (enabled) first else -1, interval = if (enabled) interval else 180),
                    r.copy(start = start.toEpochDay(), step = step, mask = mask, skips = skips))
                close()
            }) { Text("Сохранить") }
        }, dismissButton = { TextButton(onClick = close) { Text("Отмена") } })
}
