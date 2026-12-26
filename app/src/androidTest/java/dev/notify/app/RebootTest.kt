package dev.notify.app

import androidx.test.platform.app.InstrumentationRegistry
import dev.notify.app.data.*
import dev.notify.app.domain.*
import dev.notify.app.notifications.Alarms
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.LocalDateTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

// Use the same random UUID via -e rebootId for prepare, verify and cleanup.
class RebootTest {
    @Test fun fixture() {
        val args = InstrumentationRegistry.getArguments()
        val key = args.getString("rebootId")
        assumeTrue(key != null)
        val title = "Notify test " + java.util.UUID.fromString(key)
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val now = LocalDateTime.now()
        val today = now.toLocalDate().toEpochDay()
        val db = NotifyDb.get(context)
        val dao = db.store()
        val done = CountDownLatch(1)
        when (args.getString("phase")) {
            "prepare" -> {
                check(dao.goals().none { it.title == title })
                val first = now.toLocalTime().toSecondOfDay() / 60 + 2
                check(first < 1440)
                dao.save(Goal(title = title, created = today, weekly = false, minutes = 30,
                    first = first, interval = 2), Schedule(0, today, today))
                val id = dao.goals().single { it.title == title }.id
                dao.mark(id, today, 10)
                dao.add(Event(title = title, day = today + 10))
            }
            "verify" -> {
                val h = dao.read().histories.single { it.goal.title == title }
                assertEquals(10, h.progress(today))
                assertTrue(h.planned(today))
                assertTrue(dao.events().any { it.title == title && it.day == today + 10 })
                dao.mark(h.goal.id, today, 20)
                assertEquals(30, dao.read().histories.single { it.goal.title == title }.progress(today))
            }
            "cleanup" -> {
                val sql = db.openHelper.writableDatabase
                db.runInTransaction {
                    for (g in dao.goals().filter { it.title == title }) {
                        sql.execSQL("DELETE FROM Entry WHERE goal = ?", arrayOf(g.id))
                        sql.execSQL("DELETE FROM Schedule WHERE goal = ?", arrayOf(g.id))
                        sql.execSQL("DELETE FROM Goal WHERE id = ?", arrayOf(g.id))
                    }
                    sql.execSQL("DELETE FROM Event WHERE title = ?", arrayOf(title))
                }
                assertFalse(dao.goals().any { it.title == title })
                assertFalse(dao.events().any { it.title == title })
            }
            else -> error("Expected prepare, verify or cleanup")
        }
        Alarms.refresh(context, finish = { done.countDown() })
        assertTrue(done.await(10, TimeUnit.SECONDS))
    }
}
