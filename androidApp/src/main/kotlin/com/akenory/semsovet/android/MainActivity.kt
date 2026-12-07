package com.akenory.semsovet.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.ui.components.PhoneActions

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Экран во весь размер: строка состояния и полоса жестов — поверх, значки — по теме телефона.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val session = (application as SemsovetApplication).session
        val phone = AndroidPhone(this)
        // Сложение и разложение Fold окно не пересоздают (configChanges в манифесте):
        // Compose перекладывает экран под новую ширину, открытая вкладка остаётся на месте.
        setContent {
            SemsovetApp(
                session = session,
                platform = Platform.ANDROID,
                // Системная «Назад»: общий код не зависит от Android, обработчик даёт платформа (как в Персоналке).
                backHandler = { enabled, onBack -> BackHandler(enabled = enabled, onBack = onBack) },
                phone = phone,
            )
        }
    }
}

/** «Поделиться» — выбор приложения Android, «Скопировать» — буфер обмена (Android сам покажет, что скопировано). */
private class AndroidPhone(private val activity: ComponentActivity) : PhoneActions {
    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(send, null))
    }

    override fun copy(text: String) {
        val clipboard = activity.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Семсовет", text))
    }
}
