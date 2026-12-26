package dev.notify.app

import dev.notify.app.domain.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class GoalsTest {
    private val mon = LocalDate.parse("2026-12-21").toEpochDay()
    private val goal = Goal(1, "Тест", mon, false, 0)
    private val daily = Schedule(1, mon, mon, skips = 1)
    private fun entry(offset: Int, value: Int = 1) = Entry(goal = 1, day = mon + offset, value = value)

    @Test fun weekdaysAndIntervals() {
        for (step in 2..3) {
            val h = History(goal, listOf(daily.copy(start = mon + 1, step = step)), emptyList())
            assertEquals((1..10 step step).map { mon + it }, h.days(mon + 10))
        }
        val h = History(goal, listOf(daily.copy(step = 0, mask = 65)), emptyList())
        assertEquals(listOf(mon, mon + 6, mon + 7), h.days(mon + 7))
    }

    @Test fun schedulePreservesHistoryAndToday() {
        val h = History(goal, listOf(daily, daily.copy(effective = mon + 2, start = mon + 4)), listOf(entry(0)))
        assertEquals(listOf(mon, mon + 1, mon + 4), h.days(mon + 4))
        assertEquals(Status.DONE, h.status(mon, mon + 4))
    }

    @Test fun skipsResetMondayAndMissBreaksStreak() {
        val h = History(goal, listOf(daily), listOf(entry(0), entry(1, -1), entry(2)))
        assertEquals(2, h.streak(mon + 3))
        assertEquals(0, h.streak(mon + 4))
        assertFalse(h.canSkip(mon + 6))
        assertTrue(h.canSkip(mon + 7))
    }

    @Test fun undoTodayAndOffDays() {
        val rules = listOf(daily.copy(step = 2))
        val records = listOf(entry(0), entry(2))
        assertEquals(2, History(goal, rules, records).streak(mon + 2))
        assertEquals(1, History(goal, rules, records.take(1)).streak(mon + 2))
        assertEquals(0, History(goal, rules, records.take(1)).streak(mon + 3))
    }

    @Test fun weeklyUndoAndSunday() {
        val g = goal.copy(weekly = true, minutes = 30)
        val records = listOf(entry(0, 10), entry(0, 20))
        val h = History(g, emptyList(), records)
        assertTrue(h.planned(mon + 6))
        assertFalse(h.planned(mon + 7))
        assertEquals(Status.DONE, h.status(mon + 6, mon + 6))
        val undo = History(g, emptyList(), records.take(1))
        assertEquals(10, undo.progress(mon + 6))
        assertEquals(Status.MISSED, undo.status(mon, mon + 7))
    }
}
