package com.akenory.semsovet.android

import android.content.Context
import com.akenory.semsovet.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlin.coroutines.resume
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Тихие пуши через Firebase Cloud Messaging (шаг 1.9в, как в Планово): сервер будит телефон, когда в семье появилось
 * новое, — телефон забирает изменения и перерисовывает виджет «Продукты».
 *
 * Настройки Firebase — из `androidApp/google-services.json` при сборке (в BuildConfig); файла нет — пушей нет, телефон
 * узнаёт о новом при открытии. Firebase запускается только у вошедшего: без входа «Семсовет» в сеть не ходит
 * (автозапуск Firebase в манифесте выключен).
 */
object FirebasePush {
    /** В этой сборке есть настройки Firebase. */
    private val configured: Boolean get() = BuildConfig.FIREBASE_APP_ID.isNotEmpty()

    /** Токен этого телефона; нет настроек, Google Play или связи — null. */
    suspend fun token(context: Context): String? {
        if (!start(context)) return null
        return withTimeoutOrNull(TOKEN_WAIT_MS) {
            suspendCancellableCoroutine { cont ->
                FirebaseMessaging.getInstance().token.addOnCompleteListener { task ->
                    cont.resume(if (task.isSuccessful) task.result?.takeIf { it.isNotBlank() } else null)
                }
            }
        }
    }

    /** Запустить Firebase (один раз); нет настроек или Google Play — false. */
    @Synchronized
    private fun start(context: Context): Boolean {
        if (!configured) return false
        return try {
            if (FirebaseApp.getApps(context).isEmpty()) {
                val options = FirebaseOptions.Builder()
                    .setApplicationId(BuildConfig.FIREBASE_APP_ID)
                    .setApiKey(BuildConfig.FIREBASE_API_KEY)
                    .setProjectId(BuildConfig.FIREBASE_PROJECT_ID)
                    .setGcmSenderId(BuildConfig.FIREBASE_SENDER_ID)
                    .build()
                FirebaseApp.initializeApp(context.applicationContext, options)
            }
            FirebaseMessaging.getInstance().isAutoInitEnabled = true
            true
        } catch (e: Exception) {
            false
        }
    }

    private const val TOKEN_WAIT_MS = 30_000L
}

/**
 * Приём тихих пушей. Пуш — только данные `{type: sync}`: содержимого семьи в нём нет. Обмен — сразу (у пуша около
 * 10 секунд), затем перерисовка виджета; не успели — изменения придут при открытии приложения.
 */
class PushService : FirebaseMessagingService() {
    override fun onMessageReceived(message: RemoteMessage) {
        if (message.data["type"] != "sync") return
        val app = application as SemsovetApplication
        runBlocking {
            withTimeoutOrNull(INLINE_MS) { app.syncer.onPush() }
            withTimeoutOrNull(WIDGET_MS) { runCatching { ShopWidget.refresh(app) } }
        }
    }

    override fun onNewToken(token: String) {
        (application as SemsovetApplication).session.pushToken(token)
    }

    private companion object {
        const val INLINE_MS = 7_000L
        const val WIDGET_MS = 2_000L
    }
}
