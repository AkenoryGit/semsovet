package com.akenory.semsovet.data.db

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlin.coroutines.CoroutineContext

/**
 * База телефона (architecture.md п. 3): записи всех разделов по полям, очередь отправки, отметки обмена.
 * Телефон хранит не весь журнал, а последнее значение каждого поля с меткой: этого хватает для слияния,
 * журнал целиком хранит сервер.
 *
 * Любое изменение таблиц после того, как семья начнёт пользоваться приложением, — только новой версией
 * с переходом в [SemsovetMigrations]; схемы версий лежат в `shared/data/schemas`.
 */
@Database(
    entities = [FieldRow::class, OutboxRow::class, KnownScopeRow::class, SettingRow::class],
    // Число, а не VERSION: KSP не разбирает ссылку класса на свою же константу. Совпадение проверяет тест.
    version = 1,
    exportSchema = true,
)
@ConstructedBy(SemsovetDatabaseConstructor::class)
abstract class SemsovetDatabase : RoomDatabase() {
    abstract fun store(): StoreDao

    companion object {
        /** 1 — шаг 1.4: записи по полям, очередь отправки, области, отметки. */
        const val VERSION = 1
        const val FILE_NAME = "semsovet.db"
    }
}

/** Код создания базы для каждой платформы пишет Room. */
@Suppress("KotlinNoActualForExpect")
expect object SemsovetDatabaseConstructor : RoomDatabaseConstructor<SemsovetDatabase> {
    override fun initialize(): SemsovetDatabase
}

/**
 * Переходы со старых версий: телефон с прежней сборкой открывает базу без потерь. Переход с версии N
 * на N + 1 добавляется вместе с новой версией, тест проверяет, что путь есть от каждой версии.
 */
internal val SemsovetMigrations: Array<Migration> = arrayOf()

/**
 * Общие настройки базы на всех платформах: переходы, SQLite, собранный вместе с приложением (одна и та же
 * версия на любом телефоне и на компьютере), запросы — в [queryContext].
 */
fun RoomDatabase.Builder<SemsovetDatabase>.buildSemsovet(queryContext: CoroutineContext): SemsovetDatabase =
    addMigrations(*SemsovetMigrations)
        .setQueryCoroutineContext(queryContext)
        .setDriver(BundledSQLiteDriver())
        .build()
