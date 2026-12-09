package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.core.notify.Notice
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNUserNotificationCenter

/**
 * Уведомления о новом на iPhone (шаг 1.9г): решает обмен (`Syncer`, правила — `Notices`), здесь только показ — сразу,
 * без звука (06-home п. 6.4). Одно на тему: новое с тем же ключом заменяет прежнее. Разрешение спрашивают напоминания
 * о праздниках (шаг 2.9); не дали — ничего не показываем: из фона iPhone спросить не даёт.
 */
internal object IosNotices {
    private const val PREFIX = "notice-"

    fun post(notices: List<Notice>) {
        if (notices.isEmpty()) return
        val center = UNUserNotificationCenter.currentNotificationCenter()
        center.getNotificationSettingsWithCompletionHandler { settings ->
            val status = settings?.authorizationStatus
            if (status != UNAuthorizationStatusAuthorized && status != UNAuthorizationStatusProvisional) return@getNotificationSettingsWithCompletionHandler
            notices.forEach { notice ->
                val content = UNMutableNotificationContent()
                content.setTitle(notice.title)
                content.setBody(notice.text)
                content.setThreadIdentifier(notice.kind.name)
                center.addNotificationRequest(UNNotificationRequest.requestWithIdentifier(PREFIX + notice.key, content, null), withCompletionHandler = null)
            }
        }
    }
}
