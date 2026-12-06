package com.akenory.semsovet.server

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.SyncRules
import java.util.concurrent.CountDownLatch
import kotlin.concurrent.thread
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Журнал правок на настоящем PostgreSQL: номера по порядку, правки читаются такими же, какими записаны. */
class JournalTest {
    private lateinit var database: Database
    private val time = 1_765_000_000_000L

    @BeforeTest
    fun open() {
        database = Database.connect(TestDb.fresh())
    }

    @AfterTest
    fun close() = database.close()

    private fun change(scope: Scope, id: String, field: String, value: String?, counter: Int = 0) =
        Change(scope, "wish", id, field, value, Hlc(time, counter, "anya-iphone"))

    @Test
    fun changesComeBackAsWritten() {
        val wish = Scope.wish("anya")
        val changes = listOf(
            change(wish, "plaid", "title", "Плед «серый» — 3 000 ₽"),
            change(wish, "plaid", "note", null, counter = 1),
            change(wish, "plaid", "note", "x".repeat(SyncRules.VALUE_MAX), counter = 2),
        )
        val seqs = database.txBlocking { Journal.append(it, "anya", changes) }

        assertEquals(listOf(1L, 2L, 3L), seqs)
        assertEquals(changes, database.txBlocking { Journal.after(it, 0, 10) }.map { it.change })
        assertEquals(seqs.drop(1), database.txBlocking { Journal.after(it, 1, 10) }.map { it.seq })
        assertEquals(listOf(1L), database.txBlocking { Journal.after(it, 0, 1) }.map { it.seq })
    }

    @Test
    fun scopeIsReadWhole() {
        val anya = Scope.wish("anya")
        val tema = Scope.wish("tema")
        database.txBlocking { Journal.append(it, "anya", listOf(change(anya, "plaid", "title", "Плед"))) }
        database.txBlocking { Journal.append(it, "tema", listOf(change(tema, "lego", "title", "Конструктор"))) }
        database.txBlocking { Journal.append(it, "anya", listOf(change(anya, "mug", "title", "Кружка"))) }

        assertEquals(listOf("plaid", "mug"), database.txBlocking { Journal.scope(it, anya) }.map { it.id })
    }

    @Test
    fun failedPushLeavesNothing() {
        val wish = Scope.wish("anya")
        runCatching {
            database.txBlocking {
                Journal.append(it, "anya", listOf(change(wish, "plaid", "title", "Плед")))
                error("связь оборвалась")
            }
        }
        assertEquals(emptyList(), database.txBlocking { Journal.after(it, 0, 10) })
    }

    /**
     * Две отправки одновременно: вторая ждёт, пока первая не закончится. Иначе номер 2 был бы виден раньше
     * номера 1, телефон забрал бы 2 и больше никогда не спросил бы о 1.
     */
    @Test
    fun laterNumberIsNeverVisibleBeforeEarlier() {
        val wish = Scope.wish("anya")
        val firstWritten = CountDownLatch(1)
        val releaseFirst = CountDownLatch(1)
        val first = thread {
            database.txBlocking {
                Journal.append(it, "anya", listOf(change(wish, "plaid", "title", "Плед")))
                firstWritten.countDown()
                releaseFirst.await()
            }
        }
        firstWritten.await()
        val second = thread {
            database.txBlocking { Journal.append(it, "pasha", listOf(change(wish, "mug", "title", "Кружка", counter = 1))) }
        }
        Thread.sleep(500)
        assertEquals(emptyList(), database.txBlocking { Journal.after(it, 0, 10) }, "пока первая не закончилась, не видно ни одной")
        releaseFirst.countDown()
        first.join()
        second.join()
        assertEquals(listOf("plaid", "mug"), database.txBlocking { Journal.after(it, 0, 10) }.map { it.change.id })
    }
}
