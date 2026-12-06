package com.akenory.semsovet.data.db

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.sync.LocalStore
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Перезапуск приложения: база в файле, после открытия заново всё на месте, часы не уходят назад. */
class RestartTest {
    @Test
    fun reopenedDatabaseKeepsEverything() = runTest {
        val file = File.createTempFile("semsovet", ".db").apply { delete() }
        val time = 1_765_000_000_000L
        val wish = Scope.wish("anya")
        try {
            val first = semsovetDatabase(file.absolutePath)
            val store = LocalStore.open(first) { time }
            store.edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
            store.receivePage(listOf(Change(wish, "wish", "mug", "title", "Кружка", Hlc(time + 10_000, 3, "pasha-fold"))), next = 42)
            val node = store.node
            first.close()

            // После перезапуска часы телефона показывают время раньше — например, их перевели назад.
            val again = semsovetDatabase(file.absolutePath)
            val reopened = LocalStore.open(again) { time - 3_600_000L }
            assertEquals(node, reopened.node, "имя телефона то же")
            assertEquals(setOf("plaid", "mug"), reopened.records(wish, "wish").map { it.id }.toSet())
            assertEquals(42, reopened.cursor())
            assertEquals("Плед", reopened.pending(10).single().value, "неотправленное осталось в очереди")
            reopened.edit(wish, "wish", "plaid", mapOf("price" to "3000"))
            assertTrue(reopened.pending(10).all { it.hlc.node == node })
            assertTrue(reopened.pending(10).maxOf { it.hlc } > Hlc(time + 10_000, 3, "pasha-fold"), "часы продолжили с последней метки")
            again.close()
        } finally {
            listOf("", "-wal", "-shm", "-journal").forEach { File(file.absolutePath + it).delete() }
        }
    }
}
