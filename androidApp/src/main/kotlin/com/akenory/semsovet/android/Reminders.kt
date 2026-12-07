package com.akenory.semsovet.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akenory.semsovet.R
import com.akenory.semsovet.ui.components.Alarm

/**
 * Напоминания о поводах на Android (шаг 2.9): обычный будильник AlarmManager без точного времени (разрешение на
 * точные не нужно, плюс-минус несколько минут — не страшно). Поставленные помнятся в настройках приложения:
 * их снимают при пересчёте и ставят заново после перезагрузки телефона и обновления приложения.
 */
object AndroidReminders {
    private const val PREFS = "reminders"
    private const val PLAN = "plan"
    private const val CHANNEL = "occasions"
    private const val ID = "id"
    private const val TITLE = "title"
    private const val TEXT = "text"

    fun schedule(context: Context, alarms: List<Alarm>) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val manager = context.getSystemService(AlarmManager::class.java)
        read(prefs.getString(PLAN, null)).forEach { manager.cancel(pending(context, it)) }
        alarms.forEach { set(context, manager, it) }
        prefs.edit().putString(PLAN, alarms.joinToString("\n") { listOf(it.id, it.at.toString(), it.title, it.text).joinToString("\t") }).apply()
    }

    /** После перезагрузки и обновления: будильники Android забыл — поставить заново. */
    fun restore(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java)
        read(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(PLAN, null)).forEach { set(context, manager, it) }
    }

    // Разрешение проверено первой строкой: без него на Android 13+ ничего не показываем.
    @SuppressLint("MissingPermission")
    fun show(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val notifications = context.getSystemService(NotificationManager::class.java)
        notifications.createNotificationChannel(NotificationChannel(CHANNEL, "Праздники и дни рождения", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(intent.getStringExtra(TITLE))
            .setContentText(intent.getStringExtra(TEXT))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(intent.getStringExtra(ID).hashCode(), notification)
    }

    private fun set(context: Context, manager: AlarmManager, alarm: Alarm) {
        if (alarm.at <= System.currentTimeMillis()) return
        manager.set(AlarmManager.RTC_WAKEUP, alarm.at, pending(context, alarm))
    }

    /** Свой адрес у каждого напоминания: так Android различает их и снимает нужное. */
    private fun pending(context: Context, alarm: Alarm): PendingIntent = PendingIntent.getBroadcast(
        context, 0,
        Intent(context, ReminderReceiver::class.java)
            .setData(Uri.parse("semsovet-reminder:${Uri.encode(alarm.id)}"))
            .putExtra(ID, alarm.id)
            .putExtra(TITLE, alarm.title)
            .putExtra(TEXT, alarm.text),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun read(text: String?): List<Alarm> = text.orEmpty().lines().mapNotNull { line ->
        val parts = line.split('\t')
        if (parts.size != 4) return@mapNotNull null
        Alarm(parts[0], parts[1].toLongOrNull() ?: return@mapNotNull null, parts[2], parts[3])
    }
}

/** Будильник напоминания сработал — показать; телефон перезагрузился или приложение обновилось — поставить заново. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> AndroidReminders.restore(context)
            null -> AndroidReminders.show(context, intent)
        }
    }
}
