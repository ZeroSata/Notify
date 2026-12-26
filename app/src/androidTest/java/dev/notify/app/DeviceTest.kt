package dev.notify.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import dev.notify.app.data.*
import dev.notify.app.domain.*
import dev.notify.app.ui.MainActivity
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate
import java.util.UUID

class DeviceTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun databaseSurvivesReopen() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "test-${UUID.randomUUID()}.db"
        val today = LocalDate.now().toEpochDay()
        fun withDb(block: (NotifyDb) -> Unit) {
            val database = Room.databaseBuilder(context, NotifyDb::class.java, name).build()
            try { block(database) } finally { database.close() }
        }
        try {
            withDb { db ->
                val dao = db.store()
                val rule = Schedule(0, today, today, skips = 1)
                val daily = Goal(title = "Daily", created = today, weekly = false, minutes = 0)
                dao.save(daily, rule)
                val id = dao.goals().single().id
                dao.mark(id, today, 1)
                assertEquals(Status.DONE, dao.read().histories.single().status(today, today))
                dao.mark(id, today, 0, dao.entries().single().id)
                dao.mark(id, today, -1)
                dao.save(daily.copy(id = id), rule.copy(start = today + 3))
                dao.save(daily.copy(title = "Week", weekly = true, minutes = 30), rule)
                val week = dao.goals().single { it.weekly }.id
                dao.mark(week, today, 10)
                dao.mark(week, today, 20)
                assertEquals(Status.DONE, dao.read().histories.single { it.goal.weekly }.status(today, today))
                dao.mark(week, today, 0, dao.entries().single { it.value == 20 }.id)
                dao.mark(week, today - 1, 5)
                val event = dao.add(Event(title = "Saturday", day = today))
                dao.answer(event, true)
                dao.answer(event, true)
            }
            withDb { db ->
                val data = db.store().read()
                val h = data.histories.single { !it.goal.weekly }
                assertTrue(h.planned(today))
                assertFalse(h.planned(today + 1))
                assertEquals(Status.SKIP, h.status(today, today))
                assertEquals(10, data.histories.single { it.goal.weekly }.progress(today))
                assertEquals(2, data.events.size)
                assertEquals(LocalDate.ofEpochDay(today).plusYears(1).toEpochDay(), data.events.last().day)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun themeMatrixAndRestart() {
        val prefs = ui.activity.getSharedPreferences("settings", 0)
        val theme = prefs.getInt("theme", 0)
        val accent = prefs.getInt("accent", 0)
        try {
            ui.onNodeWithContentDescription("Настройки").performClick()
            for ((i, mode) in listOf("Светлая", "Тёмная").withIndex()) {
                ui.onNodeWithText(mode, substring = true).performScrollTo().performClick()
                ui.onNodeWithText("$mode").performScrollTo().assertIsSelected().assertIsDisplayed()
                for ((j, color) in listOf("Серый", "Зелёный", "Синий", "Красный", "Жёлтый").withIndex()) {
                    ui.onNodeWithText(color, substring = true).performScrollTo().performClick()
                    ui.onNodeWithText("$color").performScrollTo().assertIsSelected().assertIsDisplayed()
                    assertEquals(i + 1, prefs.getInt("theme", 0))
                    assertEquals(j, prefs.getInt("accent", 0))
                }
            }
            ui.activityRule.scenario.recreate()
            ui.onNodeWithText("Тёмная").performScrollTo().assertIsSelected().assertIsDisplayed()
            ui.onNodeWithText("Жёлтый").performScrollTo().assertIsSelected().assertIsDisplayed()
        } finally {
            prefs.edit().putInt("theme", theme).putInt("accent", accent).commit()
        }
    }

    @Test fun cardActions() {
        val db = NotifyDb.get(ui.activity)
        val store = db.store()
        val day = LocalDate.now().toEpochDay()
        val title = UUID.randomUUID().toString()
        val id = store.insert(Goal(title = title, created = day, weekly = false, minutes = 0))
        try {
            store.put(Schedule(id, day, day, skips = 1))
            ui.waitUntil(5000) { ui.onAllNodesWithContentDescription(title).fetchSemanticsNodes().isNotEmpty() }
            val box = ui.onNodeWithContentDescription(title)
            box.assertIsOff().performClick()
            ui.waitUntil(5000) { store.entries().any { it.goal == id } }
            ui.waitUntil(5000) { ui.onAllNodes(hasContentDescription(title) and isOn()).fetchSemanticsNodes().isNotEmpty() }
            box.assertIsOn().performClick()
            ui.waitUntil(5000) { store.entries().none { it.goal == id } }
            box.assertIsOff()
            ui.onNodeWithText("Статистика").performClick()
            ui.onNodeWithText(title).assertExists()
            ui.onAllNodesWithText("Серия", substring = true, useUnmergedTree = true).onFirst().assertExists()
        } finally {
            val sql = db.openHelper.writableDatabase
            sql.execSQL("DELETE FROM Entry WHERE goal = ?", arrayOf(id))
            sql.execSQL("DELETE FROM Schedule WHERE goal = ?", arrayOf(id))
            sql.execSQL("DELETE FROM Goal WHERE id = ?", arrayOf(id))
        }
    }

    @Test fun navigationAndEditor() {
        ui.onNodeWithText("Цели").performClick()
        ui.onNode(hasText("Новая цель") or hasContentDescription("Новая цель")).performClick()
        ui.onNodeWithText("До воскресенья").performClick()
        ui.onNodeWithText("Минуты").performScrollTo().performClick()
        ui.onNodeWithText("Минут").assertExists()
        ui.onNodeWithText("Отмена").performClick()
        ui.onNodeWithText("Календарь").performClick()
        ui.onNodeWithText("Событие").performScrollTo().performClick()
        ui.onNodeWithText("Сохранить").assertIsNotEnabled()
        ui.onNodeWithText("Отмена").performClick()
        ui.onNodeWithText("Статистика").performClick()
        ui.onNodeWithContentDescription("Настройки").performClick()
        ui.onNodeWithText("Тема").assertIsDisplayed()
        ui.onNodeWithText("Акцент").assertIsDisplayed()
        ui.onNodeWithText("Готово").performClick()
        ui.onNodeWithText("Сегодня").performClick()
    }
}
