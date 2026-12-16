package com.akenory.semsovet.ui.components

import com.akenory.semsovet.core.layout.Tab
import androidx.compose.runtime.staticCompositionLocalOf
import com.akenory.semsovet.data.files.Photo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Что умеет телефон за пределами экранов Compose: поделиться ссылкой (Android — выбор приложения, iPhone —
 * шторка «Поделиться») и скопировать её (шаг 1.8а), отсканировать QR-код (1.8б: Android — сканер Google Play
 * services, iPhone — VisionKit), снять или выбрать фото (2.2а). Платформа отдаёт своё в `SemsovetApp`.
 */
interface PhoneActions {
    fun sharePdf(bytes: ByteArray): Boolean = false
    fun share(text: String)

    fun copy(text: String)

    /** Камера: нашла QR-код — [onFound] с его текстом; закрыли — ничего; камеры нет — [onFail] с объяснением. */
    fun scanQr(onFound: (String) -> Unit, onFail: (String) -> Unit)

    /**
     * Фото (шаг 2.2а): [camera] — снять, иначе — выбрать из галереи, не больше [max]. Телефон сам сжимает
     * (`FileRules.fit`: до 1600 px и миниатюра до 320 px, JPEG). Закрыли — ничего; не вышло — [onFail].
     */
    fun pickPhotos(camera: Boolean, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit)

    /** Картинка магазина (шаг 2.8) → фото, сжатое как с камеры; не картинка — null. Ответ — в главном потоке. */
    fun photoFrom(bytes: ByteArray, onReady: (Photo?) -> Unit)

    /** Напоминания о поводах (шаг 2.9): заменить все поставленные раньше этими; пустой список — снять все. */
    fun remind(alarms: List<Alarm>)

    /** «Экран не гаснет» (шаг 3.3): пока открыты «Покупки» и включена настройка. */
    fun keepScreenOn(on: Boolean) {}
}

/** Напоминание для платформы: [at] — миллисекунды UTC, [id] — тот же при пересчёте. */
data class Alarm(val id: String, val at: Long, val title: String, val text: String)

/** Какую вкладку открыть, когда приложение позвали снаружи (виджет «Продукты», шаг 3.4); разбирает `SemsovetApp`. */
class IncomingTabs {
    private val _tab = MutableStateFlow<Tab?>(null)
    val tab: StateFlow<Tab?> = _tab.asStateFlow()

    fun open(tab: Tab) {
        _tab.value = tab
    }

    fun take() {
        _tab.value = null
    }

    companion object {
        val shared = IncomingTabs()
    }
}

/** «Поделиться → Семсовет» (шаг 2.8): текст со ссылкой из магазина или фото (скриншот). */
data class SharedItem(val text: String? = null, val photos: List<Photo> = emptyList())

/** Что прислали другие приложения; разбирает `ShareOpener` — шторка «В мой список». */
class IncomingShares {
    private val _item = MutableStateFlow<SharedItem?>(null)
    val item: StateFlow<SharedItem?> = _item.asStateFlow()

    fun open(item: SharedItem) {
        _item.value = item
    }

    fun take() {
        _item.value = null
    }

    companion object {
        /** Одни на приложение: в них пишут Android (Intent) и iPhone (Share Extension, шаг 2.8а). */
        val shared = IncomingShares()
    }
}

val LocalShares = staticCompositionLocalOf { IncomingShares.shared }

/**
 * Ссылки, которые пришли в приложение: открыли `semsovet://i/<код>` со страницы приглашения или отсканировали
 * QR-код (шаг 1.8б). Приложение разбирает их по одной ([take]); пока человек не вошёл, ссылка ждёт.
 */
class IncomingLinks {
    private val _link = MutableStateFlow<String?>(null)
    val link: StateFlow<String?> = _link.asStateFlow()

    fun open(text: String) {
        _link.value = text
    }

    /** Ссылка разобрана. */
    fun take() {
        _link.value = null
    }

    companion object {
        /** Одни на приложение: в них пишут Android (Intent) и iPhone (onOpenURL). */
        val shared = IncomingLinks()
    }
}

val LocalLinks = staticCompositionLocalOf { IncomingLinks.shared }

/** Без платформы (тесты): ничего не делает, но запоминает последнее; камера «видит» [qr], галерея — [photos]. */
class NoPhoneActions : PhoneActions {
    var qr: String? = null
    var photos: List<Photo> = emptyList()

    /** Откуда просили фото в последний раз: true — камера. */
    var pickedFromCamera: Boolean? = null
        private set

    var shared: String? = null
        private set
    var copied: String? = null
        private set

    override fun share(text: String) {
        shared = text
    }

    override fun copy(text: String) {
        copied = text
    }

    override fun scanQr(onFound: (String) -> Unit, onFail: (String) -> Unit) {
        qr?.let(onFound) ?: onFail("Камеры нет")
    }

    override fun pickPhotos(camera: Boolean, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        pickedFromCamera = camera
        if (photos.isEmpty()) onFail("Камеры нет") else onPicked(photos.take(if (camera) 1 else max))
    }

    override fun photoFrom(bytes: ByteArray, onReady: (Photo?) -> Unit) {
        onReady(Photo(bytes, bytes))
    }

    /** Последние поставленные напоминания. */
    var alarms: List<Alarm> = emptyList()
        private set

    override fun remind(alarms: List<Alarm>) {
        this.alarms = alarms
    }

    /** Держится ли сейчас экран включённым. */
    var screenOn = false
        private set

    override fun keepScreenOn(on: Boolean) {
        screenOn = on
    }
}

val LocalPhone = staticCompositionLocalOf<PhoneActions> { NoPhoneActions() }
