package com.akenory.semsovet.ui.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.iosSession
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.ui.components.IncomingLinks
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
fun MainViewController(scanner: QrScanner?): UIViewController {
    val phone = IosPhone(scanner)
    return ComposeUIViewController {
        SemsovetApp(session = session, platform = Platform.IOS, phone = phone)
    }.also { phone.controller = it }
}

/** Открыли `semsovet://…` (SwiftUI `onOpenURL`, шаг 1.8б): приложение разберёт ссылку само. */
fun openLink(url: String) = IncomingLinks.shared.open(url)

/** Камера для QR-кодов — на Swift (VisionKit `DataScannerViewController` из Kotlin не виден): iosApp/ContentView.swift. */
interface QrScanner {
    fun scan(result: QrResult)
}

/** Ответ камеры: нашла код или не открылась (с объяснением для человека). */
interface QrResult {
    fun found(text: String)

    fun failed(message: String)
}

/** «Поделиться» — шторка iPhone, «Скопировать» — общий буфер обмена, камера — [scanner]. */
private class IosPhone(private val scanner: QrScanner?) : PhoneActions {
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

    override fun scanQr(onFound: (String) -> Unit, onFail: (String) -> Unit) {
        val camera = scanner ?: return onFail("Камера недоступна. Попросите прислать ссылку и вставьте её вместо QR-кода.")
        camera.scan(object : QrResult {
            override fun found(text: String) = onFound(text)

            override fun failed(message: String) = onFail(message)
        })
    }
}
