package com.akenory.semsovet.ui.ios

import androidx.compose.ui.window.ComposeUIViewController
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.iosSession
import com.akenory.semsovet.data.files.Photo
import com.akenory.semsovet.data.sync.Syncer
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.ui.components.IncomingLinks
import com.akenory.semsovet.ui.components.IncomingTabs
import com.akenory.semsovet.ui.components.Alarm
import com.akenory.semsovet.ui.components.PhoneActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

// Входы для Swift (iosApp): Kotlin-имена этого файла видны там как MainViewControllerKt.*.

/** Вход и данные телефона — одни на всё время жизни приложения (шаг 1.7а). */
private val session: Session by lazy { iosSession() }

/** Обмен с сервером (шаг 1.9а): пока приложение на экране — [appActive]. */
private val syncer: Syncer by lazy { Syncer(session, CoroutineScope(SupervisorJob() + Dispatchers.Default)) }

private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** Виджет «Продукты» (шаг 3.4а): Swift отдаёт, как перерисовать виджет, приложение пишет снимок списка. */
fun watchWidget(reload: WidgetReload) = IosWidget.watch(session, background, reload)

/** Приложение на экране или свёрнуто (SwiftUI `scenePhase`): обмен и «есть новое» — только на экране. */
fun appActive(active: Boolean) {
    if (active) {
        syncer.start()
        // «Поделиться → Семсовет» (шаг 2.8а): расширение не смогло открыть приложение — забрать присланное сейчас.
        IosShares.take()
        // Отметки из виджета «Продукты» (шаг 3.4а, iOS 17).
        background.launch { runCatching { IosWidget.applyBought(session) } }
    } else {
        syncer.stop()
    }
}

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

/** Открыли `semsovet://…` (SwiftUI `onOpenURL`, шаг 1.8б): приложение разберёт ссылку само; `semsovet://share` — «Поделиться» (2.8а). */
fun openLink(url: String) = when {
    url.startsWith(IosShares.LINK) -> IosShares.take()
    // Виджет «Продукты» (шаг 3.4а): заголовок и «+» открывают «Покупки».
    url.startsWith(SHOP_LINK) -> IncomingTabs.shared.open(Tab.SHOP)
    else -> IncomingLinks.shared.open(url)
}

private const val SHOP_LINK = "semsovet://shop"

/** Камера для QR-кодов — на Swift (VisionKit `DataScannerViewController` из Kotlin не виден): iosApp/ContentView.swift. */
interface QrScanner {
    fun scan(result: QrResult)
}

/** Ответ камеры: нашла код или не открылась (с объяснением для человека). */
interface QrResult {
    fun found(text: String)

    fun failed(message: String)
}

/** «Поделиться» — шторка iPhone, «Скопировать» — общий буфер обмена, камера для QR — [scanner], фото — [IosPhotos]. */
private class IosPhone(private val scanner: QrScanner?) : PhoneActions {
    var controller: UIViewController? = null
    private val photos = IosPhotos()

    override fun pickPhotos(camera: Boolean, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        val owner = controller ?: return onFail("Окно ещё не готово — попробуйте ещё раз")
        photos.pick(owner, camera, max, onPicked, onFail)
    }

    override fun photoFrom(bytes: ByteArray, onReady: (Photo?) -> Unit) = photos.from(bytes, onReady)

    override fun remind(alarms: List<Alarm>) = IosReminders.schedule(alarms)

    override fun keepScreenOn(on: Boolean) {
        UIApplication.sharedApplication.idleTimerDisabled = on
    }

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
