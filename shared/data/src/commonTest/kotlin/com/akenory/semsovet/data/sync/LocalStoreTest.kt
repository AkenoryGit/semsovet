package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.RecordKey
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.db.FieldRow
import com.akenory.semsovet.data.db.testDatabase
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

/** Данные телефона на настоящей базе (шаг 1.4): правки, слияние, очередь отправки, транзакции. */
class LocalStoreTest {
    private var time = 1_765_000_000_000L
    private val wish = Scope.wish("anya")

    @Test
    fun editIsStoredAndQueued() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед", "price" to "3000"))

        val plaid = store.records(wish, "wish").single()
        assertEquals("plaid", plaid.id)
        assertEquals("Плед", plaid["title"])
        assertEquals("3000", plaid["price"])
        assertEquals(setOf("title", "price"), store.pending(10).map { it.field }.toSet())
        assertEquals(2, store.observePending().first())
    }

    @Test
    fun queueKeepsOnlyLastValueOfField() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед в клетку"))
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед серый"))

        val queued = store.pending(10).single()
        assertEquals("Плед серый", queued.value)
    }

    @Test
    fun editDuringSendStaysQueued() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
        val sending = store.pending(10)
        // Пока пачка летит на сервер, поле поправили ещё раз.
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед серый"))
        store.sent(sending)

        assertEquals("Плед серый", store.pending(10).single().value, "новая правка уйдёт следующей пачкой")
    }

    @Test
    fun deletedRecordIsHiddenButKept() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
        store.edit(wish, "wish", "mug", mapOf("title" to "Кружка"))
        store.delete(wish, "wish", "plaid")

        assertEquals(listOf("mug"), store.records(wish, "wish").map { it.id })
        assertEquals("Плед", store.snapshot(wish).getValue(RecordKey(wish, "wish", "plaid"))["title"])
    }

    @Test
    fun olderRemoteEditDoesNotWin() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед серый"))
        val older = Change(wish, "wish", "plaid", "title", "Плед", Hlc(time - 60_000, 0, "pasha-fold"))
        val newer = Change(wish, "wish", "plaid", "price", "3000", Hlc(time - 60_000, 1, "pasha-fold"))
        store.receivePage(listOf(older, newer), next = 2)

        val plaid = store.records(wish, "wish").single()
        assertEquals("Плед серый", plaid["title"], "своя правка новее")
        assertEquals("3000", plaid["price"], "другое поле не спорит")
        assertEquals(2, store.cursor())
    }

    @Test
    fun ownEditAfterRemoteIsNewerEvenWithLaggingClock() = runTest {
        // Часы телефона отстают на три часа, а правка пришла «из будущего» по его меркам.
        val store = LocalStore.open(testDatabase()) { time - 3 * 3_600_000L }
        store.receivePage(listOf(Change(wish, "wish", "plaid", "title", "Плед", Hlc(time, 5, "pasha-fold"))), next = 1)
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед серый"))

        assertEquals("Плед серый", store.records(wish, "wish").single()["title"])
        assertTrue(store.pending(1).single().hlc > Hlc(time, 5, "pasha-fold"))
    }

    @Test
    fun recordsScreenUpdatesItself() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        assertEquals(emptyList(), store.observe(wish, "wish").first())
        store.edit(wish, "wish", "plaid", mapOf("title" to "Плед"))
        assertEquals(listOf("Плед"), store.observe(wish, "wish").first().map { it["title"] })
    }

    @Test
    fun brokenPageIsNotHalfWritten() = runTest {
        val db = testDatabase()
        val store = LocalStore.open(db) { time }
        val good = FieldRow(wish.key, "wish", "plaid", "title", "Плед", Hlc(time, 0, "pasha-fold").encode())
        val broken = good.copy(id = "mug", hlc = "не метка")
        assertFailsWith<NullPointerException> { db.store().writeReceived(listOf(good, broken), Hlc(time, 0, "x").encode(), cursor = 7) }

        assertEquals(emptyList(), store.records(wish, "wish"), "транзакция откатилась целиком")
        assertEquals(0, store.cursor())
    }

    @Test
    fun wrongScopeOrFieldIsRefusedOnPhone() = runTest {
        val store = LocalStore.open(testDatabase()) { time }
        assertFailsWith<IllegalArgumentException> { store.edit(Scope.gift("anya"), "wish", "plaid", mapOf("title" to "Плед")) }
        assertFailsWith<IllegalArgumentException> { store.edit(wish, "wish", "plaid", mapOf("Title" to "Плед")) }
        assertNull(store.pending(1).firstOrNull())
    }
}
