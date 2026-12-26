package dev.notify.app.data

import android.content.Context
import androidx.room.*
import dev.notify.app.domain.*
import java.time.LocalDate

@Entity
data class Event(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String, val day: Long, val answered: Boolean = false
)

data class Snapshot(
    val goals: List<Goal>, val rules: List<Schedule>, val entries: List<Entry>, val events: List<Event>
) {
    val histories = goals.map { History(it, rules, entries) }
}

@Dao
abstract class Store {
    @Query("SELECT * FROM Goal ORDER BY id DESC") abstract fun goals(): List<Goal>
    @Query("SELECT * FROM Schedule") abstract fun rules(): List<Schedule>
    @Query("SELECT * FROM Entry ORDER BY id") abstract fun entries(): List<Entry>
    @Query("SELECT * FROM Event ORDER BY day") abstract fun events(): List<Event>
    @Insert abstract fun add(event: Event): Long
    @Update abstract fun update(event: Event)
    @Insert abstract fun insert(goal: Goal): Long
    @Update abstract fun update(goal: Goal)
    @Insert(onConflict = OnConflictStrategy.REPLACE) abstract fun put(rule: Schedule)
    @Insert abstract fun insert(entry: Entry)
    @Delete abstract fun remove(entry: Entry)

    @Transaction
    open fun read() = Snapshot(goals(), rules(), entries(), events())

    @Transaction
    open fun answer(id: Long, repeat: Boolean) {
        val event = events().firstOrNull { it.id == id && !it.answered } ?: return
        update(event.copy(answered = true))
        if (repeat) add(Event(title = event.title, day = LocalDate.ofEpochDay(event.day).plusYears(1).toEpochDay()))
    }

    @Transaction
    open fun save(goal: Goal, rule: Schedule) {
        val today = LocalDate.now().toEpochDay()
        val new = goal.id == 0L
        val id = if (new) insert(goal.copy(created = today)) else goal.id.also { update(goal) }
        if (!goal.weekly) put(rule.copy(goal = id, effective = if (new) today else today + 1))
    }

    @Transaction
    open fun mark(id: Long, day: Long, amount: Int, undo: Long = 0) {
        if (day != LocalDate.now().toEpochDay()) return
        val h = read().histories.firstOrNull { it.goal.id == id } ?: return
        if (!h.planned(day)) return
        if (undo != 0L) {
            h.entries(day).find { it.id == undo }?.let { remove(it) }
            return
        }
        if (h.status(day, day) != Status.OPEN) return
        if (amount == -1 && !h.canSkip(day)) return
        if (amount != -1 && (amount <= 0 || amount > h.goal.minutes.coerceAtLeast(1) - h.progress(day))) return
        insert(Entry(goal = id, day = if (h.goal.weekly) h.goal.created else day, value = amount))
    }
}

@Database(entities = [Goal::class, Schedule::class, Entry::class, Event::class], version = 1)
abstract class NotifyDb : RoomDatabase() {
    abstract fun store(): Store
    companion object {
        private var instance: NotifyDb? = null
        @Synchronized fun get(context: Context): NotifyDb =
            instance ?: Room.databaseBuilder(context.applicationContext, NotifyDb::class.java, "notify.db")
                .build().also { instance = it }
    }
}
