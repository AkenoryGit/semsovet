package com.akenory.semsovet.ui.components

import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Что умеет телефон за пределами экранов Compose (шаг 1.8а): поделиться ссылкой (Android — выбор приложения,
 * iPhone — шторка «Поделиться») и скопировать её. Платформа отдаёт своё в `SemsovetApp`.
 */
interface PhoneActions {
    fun share(text: String)

    fun copy(text: String)
}

/** Без платформы (тесты): ничего не делает, но запоминает последнее. */
class NoPhoneActions : PhoneActions {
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
}

val LocalPhone = staticCompositionLocalOf<PhoneActions> { NoPhoneActions() }
