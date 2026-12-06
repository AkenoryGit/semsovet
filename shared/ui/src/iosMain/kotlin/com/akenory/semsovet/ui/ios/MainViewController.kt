package com.akenory.semsovet.ui.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.akenory.semsovet.ui.SemsovetApp
import platform.UIKit.UIViewController

// Входы для Swift (iosApp): Kotlin-имена этого файла видны там как MainViewControllerKt.*.

/** Всё приложение — те же экраны Compose, что на Android, на весь экран iPhone. */
fun MainViewController(): UIViewController = ComposeUIViewController { SemsovetApp() }
