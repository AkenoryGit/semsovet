package com.akenory.semsovet.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.ui.SemsovetApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Экран во весь размер: строка состояния и полоса жестов — поверх, значки — по теме телефона.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val session = (application as SemsovetApplication).session
        // Сложение и разложение Fold окно не пересоздают (configChanges в манифесте):
        // Compose перекладывает экран под новую ширину, открытая вкладка остаётся на месте.
        setContent {
            SemsovetApp(
                session = session,
                platform = Platform.ANDROID,
                // Системная «Назад»: общий код не зависит от Android, обработчик даёт платформа (как в Персоналке).
                backHandler = { enabled, onBack -> BackHandler(enabled = enabled, onBack = onBack) },
            )
        }
    }
}
