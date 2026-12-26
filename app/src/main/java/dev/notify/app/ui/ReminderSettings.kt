package dev.notify.app.ui

import android.app.NotificationManager
import android.content.*
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import dev.notify.app.notifications.*

@Composable
fun ReminderSettings() {
    val context = LocalContext.current
    val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    val manager = context.getSystemService(NotificationManager::class.java)
    var exact by remember { mutableStateOf(context.exactAllowed()) }
    var clock by remember { mutableStateOf(prefs.getBoolean("alarmClock", false)) }
    var enabled by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        exact = context.exactAllowed()
        enabled = manager.areNotificationsEnabled() &&
            manager.getNotificationChannel(CHANNEL)?.importance != NotificationManager.IMPORTANCE_NONE
    }
    val uri = Uri.parse("package:${context.packageName}")
    fun open(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri))
        }
    }
    HorizontalDivider()
    Text("Доставка напоминаний", style = MaterialTheme.typography.titleMedium)
    TextButton(onClick = {
        open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
    }) { Text(if (enabled) "Уведомления включены" else "Разрешить уведомления") }
    if (!exact && Build.VERSION.SDK_INT >= 31) {
        Text("Без доступа к точным сигналам Android может задерживать напоминания.")
        Button(onClick = { open(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, uri)) }) {
            Text("Разрешить точные сигналы")
        }
    } else {
        Text("Точные сигналы разрешены")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Системный будильник", Modifier.weight(1f))
            Switch(checked = clock, onCheckedChange = {
                clock = it
                prefs.edit { putBoolean("alarmClock", it) }
                Alarms.refresh(context)
            })
        }
        Text("Если телефон задерживает уведомления, включите этот режим. Android покажет следующий сигнал как будильник. Расход батареи может вырасти.",
            style = MaterialTheme.typography.bodySmall)
    }
    Text("Если после перезагрузки напоминания не приходят, проверьте автозапуск и фоновую работу Notify в настройках телефона.")
    TextButton(onClick = { open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, uri)) }) {
        Text("Настройки приложения")
    }
    Button(enabled = enabled, onClick = {
        Alarms.test(context)
        Toast.makeText(context, "Сверните Notify и подождите 45 секунд", Toast.LENGTH_LONG).show()
    }) { Text("Проверить через 45 секунд") }
}
