package com.akenory.semsovet.ui.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.iosSession
import com.akenory.semsovet.ui.SemsovetApp
import platform.UIKit.UIViewController

// Входы для Swift (iosApp): Kotlin-имена этого файла видны там как MainViewControllerKt.*.

/** Вход и данные телефона — одни на всё время жизни приложения (шаг 1.7а). */
private val session: Session by lazy { iosSession() }

/**
 * Всё приложение — те же экраны Compose, что на Android, на весь экран iPhone. Системной «Назад» на iPhone нет:
 * на экранах-стопках — стрелка «Назад» в верхней панели.
 */
fun MainViewController(): UIViewController = ComposeUIViewController {
    SemsovetApp(session = session, platform = Platform.IOS)
}
