package com.akenory.semsovet.core.sync

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** Идентификаторы записей и телефонов: случайные, создаются на телефоне без сервера. */
object Ids {
    /** Новый идентификатор записи — UUID без дефисов, 32 знака. */
    @OptIn(ExperimentalUuidApi::class)
    fun newId(): String = Uuid.random().toHexString()

    /** Имя телефона для меток правок: короткое, случайное, создаётся один раз при установке. */
    @OptIn(ExperimentalUuidApi::class)
    fun newNode(): String = Uuid.random().toHexString().take(12)
}
