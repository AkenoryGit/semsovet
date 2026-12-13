package com.akenory.semsovet.android

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.akenory.semsovet.R
import com.akenory.semsovet.core.notify.Notice
import com.akenory.semsovet.core.notify.NoticeKind
import com.akenory.semsovet.core.notify.Notices

/**
 * Уведомления о новом на Android (шаг 1.9г): «Аня · добавлено в «Продукты»: 3 товара», «Паша идёт в магазин»,
 * «Аня · 2 новых желания», «Нина дарит «Наушники»». Решает, что показать, обмен (`Syncer`, правила — `Notices`);
 * здесь только показ. Тихо (без звука, 06-home п. 6.4), свой канал на раздел — звук включается в настройках Android.
 * Тайное на заблокированном экране — только «Подарки: есть новое». Разрешение спрашивают напоминания о праздниках
 * (шаг 2.9); без него ничего не показываем.
 */
object AndroidNotices {
    // Разрешение проверено первой строкой: без него на Android 13+ ничего не показываем.
    @SuppressLint("MissingPermission")
    fun post(context: Context, notices: List<Notice>) {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(NoticeKind.SHOP.name, "Покупки", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(NoticeKind.GIFTS.name, "Подарки", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(NoticeKind.MENU.name, "Меню", NotificationManager.IMPORTANCE_LOW))
        notices.forEach { notice ->
            // «Покупки» открывают вкладку «Покупки», остальное — приложение как было.
            val open = Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (notice.kind == NoticeKind.SHOP) open.putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SHOP)
            val pending = PendingIntent.getActivity(context, notice.key.hashCode(), open, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val builder = NotificationCompat.Builder(context, notice.kind.name)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle(notice.title)
                .setContentText(notice.text)
                .setContentIntent(pending)
                .setAutoCancel(true)
            if (notice.secret) {
                builder.setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(
                    NotificationCompat.Builder(context, notice.kind.name)
                        .setSmallIcon(R.drawable.ic_launcher_monochrome)
                        .setContentTitle(Notices.GIFTS_TITLE)
                        .setContentText(Notices.SECRET_PUBLIC)
                        .build(),
                )
            }
            NotificationManagerCompat.from(context).notify(notice.key.hashCode(), builder.build())
        }
    }
}
