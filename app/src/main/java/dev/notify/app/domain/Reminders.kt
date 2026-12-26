package dev.notify.app.domain

import java.time.*

data class Quiet(val start: Int = 0, val end: Int = 0) {
    fun defer(minute: Int): Int = when {
        start == end -> minute
        start < end -> if (minute in start until end) end else minute
        minute >= start -> 1440 + end
        minute < end -> end
        else -> minute
    }
}

fun instantAt(day: Long, minute: Int, zone: ZoneId): Long =
    LocalDate.ofEpochDay(day).atStartOfDay().plusMinutes(minute.toLong())
        .atZone(zone).toInstant().toEpochMilli()

fun History.next(after: Long, quiet: Quiet, zone: ZoneId): Long? {
    if (goal.first < 0) return null
    val today = Instant.ofEpochMilli(after).atZone(zone).toLocalDate().toEpochDay()
    // Include overnight deferrals only when the weekly period continues.
    val start = if (goal.weekly) today - 1 else today
    val last = if (goal.weekly) sunday else maxOf(today + 1, rule(today + 1)?.start ?: today) + 7
    var date = start
    while (date <= last) {
        if (planned(date) && status(date, date) == Status.OPEN) {
            for (minute in goal.first until 1440 step goal.interval) {
                val shifted = quiet.defer(minute)
                if (shifted >= 1440 && (!goal.weekly || date == sunday)) break
                val at = instantAt(date, shifted, zone)
                if (at > after) return at
            }
        }
        date = if (date == today && !goal.weekly) maxOf(date + 1, rule(today + 1)?.start ?: today) else date + 1
        if (!goal.weekly && date > today && quiet.defer(goal.first) >= 1440) return null
    }
    return null
}

fun eventTimes(day: Long, zone: ZoneId) = listOf(day - 3, day).map { instantAt(it, 540, zone) }
