package com.akenory.semsovet.ui.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.iosSession
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.ui.components.PhoneActions
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

// Входы для Swift (iosApp): Kotlin-имена этого файла видны там как MainViewControllerKt.*.

/** Вход и данные телефона — одни на всё время жизни приложения (шаг 1.7а). */
private val session: Session by lazy { iosSession() }

/**
 * Всё приложение — те же экраны Compose, что на Android, на весь экран iPhone. Системной «Назад» на iPhone нет:
 * на экранах-стопках — стрелка «Назад» в верхней панели.
 */
fun MainViewController(): UIViewController {
    val phone = IosPhone()
    return ComposeUIViewController {
        SemsovetApp(session = session, platform = Platform.IOS, phone = phone)
    }.also { phone.controller = it }
}

/** «Поделиться» — шторка iPhone, «Скопировать» — общий буфер обмена. */
private class IosPhone : PhoneActions {
    var controller: UIViewController? = null

    override fun share(text: String) {
        val owner = controller ?: return
        val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
        // На iPad шторке нужна точка привязки: середина экрана.
        sheet.popoverPresentationController?.sourceView = owner.view
        owner.presentViewController(sheet, animated = true, completion = null)
    }

    override fun copy(text: String) {
        UIPasteboard.generalPasteboard.string = text
    }
}
