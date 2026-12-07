package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.ui.components.Alarm
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNTimeIntervalNotificationTrigger
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.time.Clock

/**
 * Напоминания о поводах на iPhone (шаг 2.9): локальные уведомления, без сервера. Свои — с приставкой [PREFIX]:
 * при пересчёте снимаются все свои и ставятся заново. Разрешение iPhone спрашивает один раз, когда есть что напомнить.
 */
internal object IosReminders {
    private const val PREFIX = "reminder-"

    fun schedule(alarms: List<Alarm>) {
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.getPendingNotificationRequestsWithCompletionHandler { pending ->
            val old = pending.orEmpty().filterIsInstance<UNNotificationRequest>().map { it.identifier }.filter { it.startsWith(PREFIX) }
            if (old.isNotEmpty()) center.removePendingNotificationRequestsWithIdentifiers(old)
            if (alarms.isEmpty()) return@getPendingNotificationRequestsWithCompletionHandler
            center.requestAuthorizationWithOptions(UNAuthorizationOptionAlert or UNAuthorizationOptionSound) { granted, _ ->
                if (granted) add(center, alarms)
            }
        }
    }

    private fun add(center: UNUserNotificationCenter, alarms: List<Alarm>) {
        val now = Clock.System.now().toEpochMilliseconds()
        alarms.forEach { alarm ->
            val seconds = (alarm.at - now) / 1000.0
            if (seconds <= 0) return@forEach
            val content = UNMutableNotificationContent()
            content.setTitle(alarm.title)
            content.setBody(alarm.text)
            val trigger = UNTimeIntervalNotificationTrigger.triggerWithTimeInterval(seconds, repeats = false)
            center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(PREFIX + alarm.id, content, trigger), withCompletionHandler = null)
        }
    }
}
