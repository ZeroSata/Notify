package dev.notify.app

import dev.notify.app.domain.*
import java.time.*
import org.junit.Assert.*
import org.junit.Test

class ReminderTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val day = LocalDate.parse("2026-12-26").toEpochDay()
    private fun at(hour: Int) = instantAt(day, hour * 60, zone)
    private val g = Goal(1, "Цель", day, false, 0, 360, 180)
    private val rules = listOf(Schedule(1, day, day))

    @Test fun coalesceAndContinue() {
        val h = History(g, rules, emptyList())
        val quiet = Quiet(1320, 600)
        assertEquals(at(10), h.next(at(5), quiet, zone))
        assertEquals(at(12), h.next(at(10), quiet, zone))
    }
    @Test fun weeklyStopsAndRestarts() {
        val weekly = g.copy(weekly = true)
        val h = History(weekly, rules, emptyList())
        assertEquals(at(9), h.next(at(7), Quiet(), zone))
        assertNull(h.next(at(46), Quiet(), zone))
        val done = History(weekly, rules, listOf(Entry(goal = 1, day = day, value = 1)))
        assertNull(done.next(at(7), Quiet(), zone))
    }
    @Test fun skipAndCompletionStopToday() {
        for (value in listOf(-1, 1)) {
            val h = History(g, rules, listOf(Entry(goal = 1, day = day, value = value)))
            assertEquals(at(30), h.next(at(5), Quiet(), zone))
        }
    }
    @Test fun overnightDeferralRespectsPeriod() {
        val late = g.copy(first = 1380)
        val quiet = Quiet(1320, 420)
        assertNull(History(late, rules, emptyList()).next(at(20), quiet, zone))
        val h = History(late.copy(weekly = true), rules, emptyList())
        assertEquals(at(31), h.next(at(20), quiet, zone))
        assertNull(h.next(at(31), quiet, zone))
    }
    @Test fun eventAcrossDaylightSavingChange() {
        val event = LocalDate.parse("2026-03-30")
        val times = eventTimes(event.toEpochDay(), zone)
        assertEquals(71L * 3600000, times.last() - times.first())
    }
    @Test fun saturdayEvent() {
        assertEquals(listOf(at(9 - 72), at(9)), eventTimes(day, zone))
    }
}
