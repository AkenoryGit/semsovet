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
        database.txBlocking { c ->
            for (family in listOf(F, OTHER)) {
                c.update("INSERT INTO person (id, name) VALUES (?, 'Паша')", "owner-$family")
                c.update("INSERT INTO family (id, name, owner_id) VALUES (?, 'Семья', ?)", family, "owner-$family")
            }
        }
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
        val seqs = database.txBlocking { Journal.append(it, F, "anya", changes) }

        assertEquals(listOf(1L, 2L, 3L), seqs)
        assertEquals(changes, database.txBlocking { Journal.after(it, F, 0, 10) }.map { it.change })
        assertEquals(seqs.drop(1), database.txBlocking { Journal.after(it, F, 1, 10) }.map { it.seq })
        assertEquals(listOf(1L), database.txBlocking { Journal.after(it, F, 0, 1) }.map { it.seq })
    }

    @Test
    fun scopeIsReadWhole() {
        val anya = Scope.wish("anya")
        val tema = Scope.wish("tema")
        database.txBlocking { Journal.append(it, F, "anya", listOf(change(anya, "plaid", "title", "Плед"))) }
        database.txBlocking { Journal.append(it, F, "tema", listOf(change(tema, "lego", "title", "Конструктор"))) }
        database.txBlocking { Journal.append(it, F, "anya", listOf(change(anya, "mug", "title", "Кружка"))) }

        assertEquals(listOf("plaid", "mug"), database.txBlocking { Journal.scope(it, F, anya) }.map { it.id })
    }

    @Test
    fun failedPushLeavesNothing() {
        val wish = Scope.wish("anya")
        runCatching {
            database.txBlocking {
                Journal.append(it, F, "anya", listOf(change(wish, "plaid", "title", "Плед")))
                error("связь оборвалась")
            }
        }
        assertEquals(emptyList(), database.txBlocking { Journal.after(it, F, 0, 10) })
    }

    /** Журнал — по семьям: у каждой семьи свои области `family` и `menu`, чужие правки не видны. */
    @Test
    fun familiesDoNotSeeEachOther() {
        database.txBlocking { Journal.append(it, F, "anya", listOf(change(Scope.Family, "f", "name", "Ивановы"))) }
        database.txBlocking { Journal.append(it, OTHER, "nina", listOf(change(Scope.Family, "f", "name", "Петровы"))) }

        assertEquals(listOf("Ивановы"), database.txBlocking { Journal.after(it, F, 0, 10) }.map { it.change.value })
        assertEquals(listOf("Петровы"), database.txBlocking { Journal.scope(it, OTHER, Scope.Family) }.map { it.value })
        // Удалили семью — удалился её журнал.
        database.txBlocking { it.update("DELETE FROM family WHERE id = ?", OTHER) }
        assertEquals(1, database.txBlocking { c -> c.queryOne("SELECT count(*) FROM change_log") { it.getInt(1) } })
    }

    /** «Забыть» человека: его желания, подарки ему и запись его профиля; чужое остаётся. */
    @Test
    fun forgetRemovesPersonOnly() {
        database.txBlocking {
            Journal.append(
                it, F, "anya",
                listOf(
                    change(Scope.wish("anya"), "plaid", "title", "Плед"),
                    change(Scope.gift("anya"), "plaid", "vote", "pasha"),
                    change(Scope.Family, "anya", "birthday", "1990-03-14"),
                    change(Scope.Family, "pasha", "birthday", "1989-05-01"),
                    change(Scope.wish("pasha"), "mug", "title", "Кружка"),
                ),
            )
        }
        assertEquals(3, database.txBlocking { Journal.forget(it, F, "anya") })
        assertEquals(listOf("pasha", "mug"), database.txBlocking { Journal.after(it, F, 0, 10) }.map { it.change.id })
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
                Journal.append(it, F, "anya", listOf(change(wish, "plaid", "title", "Плед")))
                firstWritten.countDown()
                releaseFirst.await()
            }
        }
        firstWritten.await()
        val second = thread {
            database.txBlocking { Journal.append(it, F, "pasha", listOf(change(wish, "mug", "title", "Кружка", counter = 1))) }
        }
        Thread.sleep(500)
        assertEquals(emptyList(), database.txBlocking { Journal.after(it, F, 0, 10) }, "пока первая не закончилась, не видно ни одной")
        releaseFirst.countDown()
        first.join()
        second.join()
        assertEquals(listOf("plaid", "mug"), database.txBlocking { Journal.after(it, F, 0, 10) }.map { it.change.id })
    }

    private companion object {
        const val F = "ivanovy"
        const val OTHER = "petrovy"
    }
}
