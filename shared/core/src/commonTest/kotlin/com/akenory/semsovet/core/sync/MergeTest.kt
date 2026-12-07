package com.akenory.semsovet.core.sync

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MergeTest {
    private val wish = Scope.wish("anya")

    private fun change(field: String, value: String?, wall: Long, node: String = "a", counter: Int = 0) =
        Change(wish, "wish", "w1", field, value, Hlc(wall, counter, node))

    @Test
    fun laterStampWinsPerField() {
        val state = MergedState()
        state.apply(change("title", "Наушники", 10))
        state.apply(change("title", "Наушники с шумодавом", 20))
        state.apply(change("title", "Старое", 15))
        assertEquals("Наушники с шумодавом", state.record(RecordKey(wish, "wish", "w1"))!!["title"]!!.value)
    }

    @Test
    fun differentFieldsDoNotConflict() {
        val state = MergedState()
        state.apply(change("title", "Плед", 10, node = "anya"))
        state.apply(change("price", "3500", 9, node = "pasha"))
        val fields = state.snapshot(wish).values.single()
        assertEquals(mapOf("title" to "Плед", "price" to "3500"), fields)
    }

    @Test
    fun orderAndRepeatsDoNotMatter() {
        val random = Random(7)
        val changes = List(200) {
            change(listOf("title", "price", "link").random(random), random.nextInt(100).toString(), random.nextLong(50), node = listOf("a", "b", "c").random(random), counter = random.nextInt(3))
        }
        val reference = MergedState().apply { applyAll(changes) }.snapshot(wish)
        repeat(20) {
            val shuffled = (changes + changes.take(50)).shuffled(random)
            assertEquals(reference, MergedState().apply { applyAll(shuffled) }.snapshot(wish))
        }
    }

    @Test
    fun deleteIsSoftAndKeepsFields() {
        val state = MergedState()
        state.apply(change("title", "Самокат", 10))
        state.apply(change(Change.DELETED, Change.TRUE_TEXT, 20))
        val key = RecordKey(wish, "wish", "w1")
        assertTrue(state.isDeleted(key))
        assertEquals("Самокат", state.record(key)!!["title"]!!.value)
    }

    @Test
    fun dropScopeErasesOnlyThatScope() {
        val state = MergedState()
        state.apply(change("title", "Плед", 10))
        state.apply(Change(Scope.gift("anya"), "vote", "v1", "on", Change.TRUE_TEXT, Hlc(11, 0, "a")))
        state.dropScope(Scope.gift("anya"))
        assertEquals(setOf(wish), state.scopes)
    }
}
