package dev.notify.app.notifications

import android.Manifest
import androidx.core.content.edit
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import dev.notify.app.data.*
import dev.notify.app.domain.*
import dev.notify.app.ui.MainActivity
import java.time.*
import java.util.concurrent.Executors

fun Context.quiet(): Quiet {
    val p = getSharedPreferences("settings", Context.MODE_PRIVATE)
    return Quiet(p.getInt("from", 0), p.getInt("until", 0))
}

private const val CHANNEL = "reminders"
private const val FLAGS = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
private data class Notice(val tag: String, val at: Long, val title: String, val text: String, val repeat: Long = 0)

object Alarms {
    private val worker = Executors.newSingleThreadExecutor()

    fun refresh(context: Context, due: Long = 0, finish: () -> Unit = {}, change: Store.() -> Unit = {}) {
        val app = context.applicationContext
        worker.execute {
            try {
                val store = NotifyDb.get(app).store()
                change(store)
                schedule(app, store.read(), due)
            } finally {
                finish()
            }
        }
    }

    private fun schedule(c: Context, data: Snapshot, due: Long) {
        val manager = c.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Напоминания", NotificationManager.IMPORTANCE_DEFAULT))
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone).toEpochDay()
        val quiet = c.quiet()
        // Opening the app while Android delays an alarm must not discard the pending slot.
        val state = c.getSharedPreferences("alarm", Context.MODE_PRIVATE)
        val scheduled = state.getLong("next", 0)
        val pendingTime = if (due == 0L || due == scheduled) scheduled else 0L
        val from = if (pendingTime in 1..now) maxOf(pendingTime - 1, instantAt(today, 0, zone) - 1) else now
        val notices = mutableListOf<Notice>()
        for (h in data.histories) {
            val tag = "goal-${h.goal.id}"
            if (!h.planned(today) || h.status(today, today) != Status.OPEN || h.goal.first < 0) manager.cancel(tag, 1)
            fun append(after: Long): Long? {
                val at = h.next(after, quiet, zone) ?: return null
                notices.add(Notice(tag, at, h.goal.title, "Пора заняться целью"))
                return at
            }
            if ((append(from) ?: Long.MAX_VALUE) <= now) append(now)
        }
        for (event in data.events) {
            val tag = "event-${event.id}"
            if (event.answered) {
                manager.cancel(tag, 1)
                continue
            }
            eventTimes(event.day, zone).forEachIndexed { index, at ->
                if (at > from) notices.add(Notice(tag, at, event.title,
                    if (index == 0) "Через три дня" else "Сегодня", if (index == 1) event.id else 0))
            }
        }
        val next = notices.filter { it.at > now }.minOfOrNull { it.at }
        val alarm = c.getSystemService(AlarmManager::class.java)
        val intent = Intent(c, AlarmReceiver::class.java).putExtra("due", next ?: 0L)
        val pending = PendingIntent.getBroadcast(c, 0, intent, FLAGS)
        if (next == null) alarm.cancel(pending)
        else alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
        state.edit { putLong("next", next ?: 0L) }
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED) return
        for (notice in notices.filter { it.at <= now }) {
            val open = PendingIntent.getActivity(c, 0, Intent(c, MainActivity::class.java), FLAGS)
            val builder = Notification.Builder(c, CHANNEL).setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(notice.title).setContentText(notice.text).setAutoCancel(true).setContentIntent(open)
            if (notice.repeat > 0) {
                val answer = Intent(c, AlarmReceiver::class.java).setAction("repeat").putExtra("id", notice.repeat)
                val action = PendingIntent.getBroadcast(c, notice.repeat.toInt(), answer, FLAGS)
                builder.addAction(Notification.Action.Builder(null, "Повторить через год", action).build())
            }
            manager.notify(notice.tag, 1, builder.build())
        }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val result = goAsync()
        Alarms.refresh(context, intent.getLongExtra("due", 0), { result.finish() }) {
            if (intent.action == "repeat") answer(intent.getLongExtra("id", 0), true)
        }
    }
}
