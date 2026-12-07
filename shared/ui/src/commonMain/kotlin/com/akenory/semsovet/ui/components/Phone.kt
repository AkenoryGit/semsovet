package com.akenory.semsovet.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Что умеет телефон за пределами экранов Compose: поделиться ссылкой (Android — выбор приложения, iPhone —
 * шторка «Поделиться») и скопировать её (шаг 1.8а), отсканировать QR-код (1.8б: Android — сканер Google Play
 * services, iPhone — VisionKit). Платформа отдаёт своё в `SemsovetApp`.
 */
interface PhoneActions {
    fun share(text: String)

    fun copy(text: String)

    /** Камера: нашла QR-код — [onFound] с его текстом; закрыли — ничего; камеры нет — [onFail] с объяснением. */
    fun scanQr(onFound: (String) -> Unit, onFail: (String) -> Unit)
}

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

/** Без платформы (тесты): ничего не делает, но запоминает последнее; камера «видит» [qr]. */
class NoPhoneActions : PhoneActions {
    var qr: String? = null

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
}

val LocalPhone = staticCompositionLocalOf<PhoneActions> { NoPhoneActions() }
