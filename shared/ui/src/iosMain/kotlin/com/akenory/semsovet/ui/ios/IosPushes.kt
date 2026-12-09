package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.UIKit.UIApplication
import platform.UIKit.registerForRemoteNotifications

/**
 * Тихие пуши на iPhone (шаг 1.9в, как в Планово): вошли — попросить у iPhone токен APNs. Разрешения на уведомления
 * для этого не нужно: пуш без текста только будит приложение. Токен приходит в `AppDelegate` (Swift) →
 * `onPushToken` → `Session.pushToken`; серверу его сообщает обмен.
 */
internal object IosPushes {
    private var started = false

    fun start(session: Session, scope: CoroutineScope) {
        if (started) return
        started = true
        scope.launch {
            session.state
                .map { (it as? SessionState.SignedIn)?.account?.personId }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { withContext(Dispatchers.Main) { UIApplication.sharedApplication.registerForRemoteNotifications() } }
        }
    }

    /** Токен APNs — байты; серверу — шестнадцатеричной строкой. */
    fun hex(token: NSData): String = token.toByteArray().joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
}
