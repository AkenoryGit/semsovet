package com.akenory.semsovet.data.db

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.sync.LocalStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Переходы схемы: у каждой версии базы есть схема в `shared/data/schemas` и путь до нынешней версии,
 * а база любой прежней версии — как файл на телефоне до новой сборки — открывается без потерь.
 * Таблицы прежней версии строятся по её схеме, которую когда-то записал Room ([createVersion]).
 */
class MigrationTest {
    @Test
    fun everyVersionHasSchemaAndPathToCurrent() {
        assertTrue(schemaFile(SemsovetDatabase.VERSION).exists(), "схема версии ${SemsovetDatabase.VERSION} не записана")
        assertTrue(schemaFile(SemsovetDatabase.VERSION).readText().contains("\"version\": ${SemsovetDatabase.VERSION},"), "VERSION = version в @Database")
        (1 until SemsovetDatabase.VERSION).forEach { from ->
            assertTrue(schemaFile(from).exists(), "нет схемы версии $from")
            assertTrue(SemsovetMigrations.any { it.startVersion == from && it.endVersion == from + 1 }, "нет перехода $from → ${from + 1}")
        }
    }

    @Test
    fun everyOldVersionOpensWithData() = runTest {
        (1..SemsovetDatabase.VERSION).forEach { version ->
            val file = File.createTempFile("semsovet-v$version", ".db").apply { delete() }
            val path = file.absolutePath
            try {
                BundledSQLiteDriver().open(path).useConnection { raw ->
                    createVersion(raw, version)
                    raw.exec("INSERT INTO field (scope, entity, id, field, value, hlc) VALUES ('wish:anya', 'wish', 'plaid', 'title', 'Плед', '001765000000000:0000:pasha-fold')")
                    raw.exec("INSERT INTO setting (`key`, value) VALUES ('node', 'anya-iphone')")
                }
                val db = semsovetDatabase(path)
                try {
                    val store = LocalStore.open(db) { 1_765_000_000_000L }
                    assertEquals("anya-iphone", store.node, "версия $version: имя телефона")
                    assertEquals("Плед", store.records(Scope.wish("anya"), "wish").single()["title"], "версия $version: записи")
                } finally {
                    db.close()
                }
                BundledSQLiteDriver().open(path).useConnection { raw ->
                    assertEquals(SemsovetDatabase.VERSION.toLong(), raw.long("PRAGMA user_version"))
                }
            } finally {
                listOf("", "-wal", "-shm", "-journal").forEach { File(path + it).delete() }
            }
        }
    }
}

/** Таблицы и служебная таблица Room версии [version] — из её JSON-схемы, которую записал Room. */
internal fun createVersion(raw: SQLiteConnection, version: Int) {
    var table = ""
    for (line in schemaFile(version).readLines()) {
        val key = line.trim()
        when {
            key.startsWith("\"tableName\"") -> table = key.substringAfter(": \"").substringBeforeLast("\"")
            key.startsWith("\"createSql\"") -> raw.exec(unescape(key.substringAfter(": \"").substringBeforeLast("\"")).replace("\${TABLE_NAME}", table))
        }
    }
    val schema = schemaFile(version).readText()
    Regex("\"(CREATE TABLE IF NOT EXISTS room_master_table[^\"]*|INSERT OR REPLACE INTO room_master_table[^\"]*)\"")
        .findAll(schema.replace("\\\"", "\u0001"))
        .forEach { raw.exec(it.groupValues[1].replace("\u0001", "\"")) }
    raw.exec("PRAGMA user_version = $version")
}

internal fun schemaFile(version: Int): File {
    val relative = "schemas/com.akenory.semsovet.data.db.SemsovetDatabase/$version.json"
    return listOf(File(relative), File("shared/data/$relative")).firstOrNull { it.exists() } ?: File(relative)
}

private fun unescape(json: String) = json.replace("\\\"", "\"").replace("\\\\", "\\")

internal inline fun <T> SQLiteConnection.useConnection(block: (SQLiteConnection) -> T): T =
    try {
        block(this)
    } finally {
        close()
    }

internal fun SQLiteConnection.exec(sql: String) {
    val statement = prepare(sql)
    try {
        while (statement.step()) {
            // строки ответа не нужны
        }
    } finally {
        statement.close()
    }
}

internal fun SQLiteConnection.long(sql: String): Long {
    val statement = prepare(sql)
    try {
        statement.step()
        return statement.getLong(0)
    } finally {
        statement.close()
    }
}
