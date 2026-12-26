package dev.notify.app.domain

import androidx.room.Entity
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val created: Long,
    val weekly: Boolean,
    val minutes: Int,
    val first: Int = -1,
    val interval: Int = 180
)

// Days are local epoch days. Step 0 uses a Monday-first weekday mask.
@Entity(primaryKeys = ["goal", "effective"])
data class Schedule(
    val goal: Long, val effective: Long, val start: Long,
    val step: Int = 1, val mask: Int = 127, val skips: Int = 0
)

@Entity
data class Entry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goal: Long, val day: Long, val value: Int
)

fun monday(day: Long) = day - LocalDate.ofEpochDay(day).dayOfWeek.value + 1
enum class Status(val label: String) {
    OPEN("В процессе"), DONE("Выполнено"), SKIP("Пропуск"), MISSED("Без отметки")
}

class History(val goal: Goal, schedules: List<Schedule>, entries: List<Entry>) {
    private val rules = schedules.filter { it.goal == goal.id }.sortedBy { it.effective }
    private val records = entries.filter { it.goal == goal.id }.groupBy { it.day }
    val sunday = monday(goal.created) + 6
    fun rule(day: Long) = rules.lastOrNull { it.effective <= day }
    fun planned(day: Long): Boolean {
        if (day < goal.created) return false
        if (goal.weekly) return day <= sunday
        val r = rule(day) ?: return false
        if (day < r.start) return false
        return if (r.step > 0) (day - r.start) % r.step == 0L
            else r.mask and (1 shl (LocalDate.ofEpochDay(day).dayOfWeek.value - 1)) != 0
    }

    fun entries(day: Long) = records[if (goal.weekly) goal.created else day].orEmpty()
    fun progress(day: Long) = entries(day).sumOf { it.value.coerceAtLeast(0) }
    fun status(day: Long, today: Long) = when {
        entries(day).any { it.value < 0 } -> Status.SKIP
        progress(day) >= goal.minutes.coerceAtLeast(1) -> Status.DONE
        (if (goal.weekly) sunday else day) < today -> Status.MISSED
        else -> Status.OPEN
    }

    fun canSkip(day: Long) = !goal.weekly && planned(day) && entries(day).isEmpty() &&
        (monday(day)..day).count { status(it, day) == Status.SKIP } < (rule(day)?.skips ?: 0)

    fun days(today: Long) = if (goal.weekly) listOf(goal.created)
        else (goal.created..today).filter(::planned)

    fun streak(today: Long) = if (goal.weekly) 0 else days(today).fold(0) { count, day ->
        when (status(day, today)) {
            Status.DONE -> count + 1
            Status.MISSED -> 0
            else -> count
        }
    }
}
