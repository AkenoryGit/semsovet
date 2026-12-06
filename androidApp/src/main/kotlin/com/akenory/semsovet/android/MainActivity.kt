package com.akenory.semsovet.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akenory.semsovet.ui.SemsovetApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Экран во весь размер: строка состояния и полоса жестов — поверх, значки — по теме телефона.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Сложение и разложение Fold окно не пересоздают (configChanges в манифесте):
        // Compose перекладывает экран под новую ширину, открытая вкладка остаётся на месте.
        setContent { SemsovetApp() }
    }
}
