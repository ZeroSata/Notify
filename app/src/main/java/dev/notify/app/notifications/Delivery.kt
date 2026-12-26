package dev.notify.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.*
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PersistableBundle
import android.util.Log
import dev.notify.app.ui.MainActivity

fun Context.exactAllowed() = Build.VERSION.SDK_INT < 31 ||
    getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

internal fun Context.arm(next: Long?, pending: PendingIntent) {
    val alarms = getSystemService(AlarmManager::class.java)
    if (next == null) {
        alarms.cancel(pending)
        return
    }
    if (exactAllowed()) {
        try {
            if (getSharedPreferences("settings", Context.MODE_PRIVATE).getBoolean("alarmClock", false)) {
                val show = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                alarms.setAlarmClock(AlarmManager.AlarmClockInfo(next, show), pending)
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
            }
            return
        } catch (_: SecurityException) {
            // Access may have been revoked since the check.
        }
    }
    alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending)
}

// One persisted job for the next slot, independent of the boot broadcast.
// The same serial queue handles both triggers and consumes each slot once.
class ReminderBackup : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        Alarms.refresh(this, finish = { jobFinished(params, false) })
        return true
    }

    override fun onStopJob(params: JobParameters) = false

    companion object {
        private const val ID = 731
        fun sync(context: Context, next: Long?) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val previous = scheduler.getPendingJob(ID)
            if (next == null) {
                if (previous != null) scheduler.cancel(ID)
                return
            }
            if (previous?.extras?.getLong("at") == next) return
            val delay = (next - System.currentTimeMillis()).coerceAtLeast(0)
            val job = JobInfo.Builder(ID, ComponentName(context, ReminderBackup::class.java))
                .setExtras(PersistableBundle().apply { putLong("at", next) })
                .setPersisted(true)
                .setMinimumLatency(delay)
                .setOverrideDeadline(delay + 60_000)
                .build()
            if (scheduler.schedule(job) != JobScheduler.RESULT_SUCCESS) {
                Log.w("Notify", "Backup job unavailable")
            }
        }
    }
}
