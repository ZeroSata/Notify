package dev.notify.app.ui

import android.app.DatePickerDialog
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Alignment
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.runtime.saveable.rememberSaveable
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Editor(old: History?, today: Long, close: () -> Unit, save: (Goal, Schedule) -> Unit) {
    val g = old?.goal ?: Goal(title = "", created = today, weekly = false, minutes = 0)
    val r = old?.rule(today + 1) ?: Schedule(g.id, today, today)
    var title by rememberSaveable { mutableStateOf(g.title) }
    var weekly by rememberSaveable { mutableStateOf(g.weekly) }
    var unit by rememberSaveable { mutableIntStateOf(if (g.minutes == 0) 0 else 1) }
    var target by rememberSaveable { mutableStateOf(g.minutes.takeIf { it > 0 }?.toString() ?: "") }
    var start by rememberSaveable { mutableStateOf(LocalDate.ofEpochDay(r.start)) }
    var step by rememberSaveable { mutableIntStateOf(r.step) }
    var mask by rememberSaveable { mutableIntStateOf(r.mask) }
    var skips by rememberSaveable { mutableIntStateOf(r.skips) }
    var enabled by rememberSaveable { mutableStateOf(g.first >= 0) }
    var first by rememberSaveable { mutableIntStateOf(g.first.takeIf { it >= 0 } ?: 540) }
    var repeat by rememberSaveable { mutableStateOf(g.interval.toString()) }
    val context = LocalContext.current
    val minutes = if (unit == 0) 0 else (target.toIntOrNull()?.takeIf { it in 1..10080 } ?: 0) * if (unit == 2) 60 else 1
    val interval = repeat.toIntOrNull() ?: 0
    val valid = title.isNotBlank() && (weekly || step != 0 || mask != 0) &&
    (unit == 0 || minutes in 1..(if (weekly) 10080 else 1440)) && (!enabled || interval in 1..1440)

    Dialog(onDismissRequest = close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().safeDrawingPadding().imePadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(if (old == null) "Новая цель" else "Изменить цель", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = close) { Text("Отмена") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Основное", style = MaterialTheme.typography.titleLarge)
                    Panel {
                        OutlinedTextField(title, { title = it.take(100) }, modifier = Modifier.fillMaxWidth(), label = { Text("Название") }, singleLine = true)
                        if (old == null) {
                            Choices("Период", listOf("Регулярно", "До воскресенья"), if (weekly) 1 else 0) { weekly = it == 1 }
                        }
                    }
                    if (old == null) {
                        Text("Выполнение", style = MaterialTheme.typography.titleLarge)
                        Panel {
                            Choices("Отметка", listOf("Галочка", "Минуты", "Часы"), unit) { unit = it }
                            if (unit != 0) OutlinedTextField(target, { target = it.filter(Char::isDigit).take(5) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text(if (unit == 1) "Минут" else "Часов") })
                        }
                    }
                    if (!weekly) {
                        Text("Расписание", style = MaterialTheme.typography.titleLarge)
                        Panel {
                            if (old != null) Hint("Изменения вступят в силу завтра")
                            Choices("Повторять", periods, step) { step = it }
                            if (step == 0) {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    weekdays.forEachIndexed { index, name ->
                                        val bit = 1 shl index
                                        FilterChip(mask and bit != 0, { mask = mask xor bit }, { Text(name) })
                                    }
                                }
                                if (mask == 0) Hint("Выберите хотя бы один день")
                            }
                            TextButton(onClick = {
                                    DatePickerDialog(context, { _, y, m, d -> start = LocalDate.of(y, m + 1, d) },
                                    start.year, start.monthValue - 1, start.dayOfMonth).show()
                            }) { Text("Начало · ${pretty(start.toEpochDay())}") }
                        }
                    }
                    Panel {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Напоминания", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Switch(enabled, { enabled = it })
                        }
                        if (enabled) {
                            TimeButton("Первое", first) { first = it }
                            OutlinedTextField(repeat, { repeat = it.filter(Char::isDigit).take(4) },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text("Интервал, мин (1–1440)") })
                        }
                    }
                    if (!weekly) {
                        Text("Дополнительно", style = MaterialTheme.typography.titleLarge)
                        Panel {
                            Choices("Пропусков в неделю", (0..7).map { it.toString() }, skips) { skips = it }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                Button(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp).heightIn(min = 48.dp),
                    shape = MaterialTheme.shapes.small, enabled = valid, onClick = {
                        save(g.copy(title = title.trim(), weekly = weekly, minutes = minutes,
                        first = if (enabled) first else -1, interval = if (enabled) interval else 180),
                        r.copy(start = start.toEpochDay(), step = step, mask = mask, skips = skips))
                        close()
                }) { Text("Сохранить") }
            }
        }
    }
}
