package com.akenory.semsovet.data.db

import com.akenory.semsovet.data.sync.LocalStore
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Файл базы телефона на платформе: открыть и стереть целиком (вместе с журналом SQLite). */
interface DatabaseFile {
    fun open(): SemsovetDatabase

    /** Стереть файлы базы. Базы нет — ничего не делать. */
    fun delete()
}

/**
 * Данные семьи на этом телефоне (architecture.md п. 3.3). База открывается с первым входом (решение шага 1.4)
 * и стирается целиком при выходе и когда сервер ответил «вход устарел» (401): на телефоне, где вышли или
 * который потерян, данных семьи не остаётся. После нового входа всё возвращается с сервера.
 */
class PhoneData(private val file: DatabaseFile) {
    private val lock = Mutex()
    private var db: SemsovetDatabase? = null
    private var store: LocalStore? = null

    /** Записи семьи; база открывается при первом обращении. */
    suspend fun store(): LocalStore = lock.withLock {
        store ?: LocalStore.open(db ?: file.open().also { db = it }).also { store = it }
    }

    /** Стереть базу: закрыть и удалить файлы. Следующий [store] начнёт с пустой. */
    suspend fun wipe() = lock.withLock {
        db?.close()
        db = null
        store = null
        file.delete()
    }
}
