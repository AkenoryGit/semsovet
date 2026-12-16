package com.akenory.semsovet.ui.ios

import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.NSURL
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import platform.Foundation.NSData
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIPasteboard
import platform.UIKit.UIViewController
import platform.UIKit.popoverPresentationController

// Входы для Swift (iosApp): Kotlin-имена этого файла видны там как MainViewControllerKt.*.

/** Вход и данные телефона — одни на всё время жизни приложения (шаг 1.7а). */
private val session: Session by lazy { iosSession() }

/** Обмен с сервером (шаг 1.9а): пока приложение на экране — [appActive]; свёрнутое будит пуш (1.9в), новое — уведомлением (1.9г). */
private val syncer: Syncer by lazy { Syncer(session, CoroutineScope(SupervisorJob() + Dispatchers.Default), onNotices = IosNotices::post) }

private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/**
 * Запуск приложения (Swift, `iOSApp.init`) — и с окном, и когда тихий пуш будит его в фоне. Виджет «Продукты»
 * (шаг 3.4а): Swift отдаёт, как перерисовать виджет, приложение пишет снимок списка. Тихие пуши (шаг 1.9в): вошли —
 * попросить у iPhone токен. Повторный вызов ничего не меняет.
 */
fun startApp(widgets: WidgetReload) {
    IosWidget.watch(session, background, widgets)
    IosPushes.start(session, background)
}

/** iPhone выдал токен тихих пушей (Swift, `AppDelegate`); null — не вышло (нет связи или подписи с пушами). */
fun onPushToken(token: NSData?) = session.pushToken(token?.let(IosPushes::hex))

/**
 * Тихий пуш «в семье есть новое» (Swift, `AppDelegate`): забрать изменения и перерисовать виджет. [done] — получили ли
 * (iPhone ждёт ответа не дольше 30 секунд).
 */
fun onRemotePush(done: (Boolean) -> Unit) {
    background.launch {
        val ok = withTimeoutOrNull(PUSH_WAIT_MS) { runCatching { syncer.onPush() }.getOrDefault(false) } ?: false
        runCatching { IosWidget.refresh(session) }
        withContext(Dispatchers.Main) { done(ok) }
    }
}

private const val PUSH_WAIT_MS = 25_000L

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
    @OptIn(kotlinx.cinterop.ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
    override fun sharePdf(bytes: ByteArray): Boolean {
        val owner = controller ?: return false
        val path = NSTemporaryDirectory().trimEnd('/') + "/semsovet-" + NSUUID().UUIDString + ".pdf"
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        if (!data.writeToFile(path, atomically = true)) return false
        val sheet = UIActivityViewController(activityItems = listOf(NSURL.fileURLWithPath(path)), applicationActivities = null)
        sheet.popoverPresentationController?.sourceView = owner.view
        owner.presentViewController(sheet, animated = true, completion = null)
        return true
    }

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
