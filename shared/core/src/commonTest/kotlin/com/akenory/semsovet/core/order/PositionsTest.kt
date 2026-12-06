package com.akenory.semsovet.core.order

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class PositionsTest {
    @Test
    fun betweenIsStrictlyBetween() {
        val first = Positions.first()
        val after = Positions.between(first, null)
        val before = Positions.between(null, first)
        val middle = Positions.between(first, after)
        assertTrue(before < first && first < middle && middle < after)
        assertEquals("V", first)
    }

    @Test
    fun randomInsertsKeepOrderAndValidKeys() {
        val random = Random(42)
        val list = mutableListOf<String>()
        repeat(2000) {
            val index = random.nextInt(list.size + 1)
            val position = Positions.between(list.getOrNull(index - 1), list.getOrNull(index))
            assertTrue(Positions.isValid(position), "позиция «$position»")
            list.add(index, position)
        }
        assertEquals(list.sorted(), list)
        assertEquals(list.size, list.toSet().size)
    }

    @Test
    fun hundredAppendsOrPrependsStayShort() {
        // Позиция растёт примерно на знак за 5 добавлений в конец: список желаний в сотню — около 20 знаков.
        var last = Positions.first()
        var first = last
        repeat(100) {
            last = Positions.between(last, null)
            first = Positions.between(null, first)
        }
        assertTrue(last.length <= 25, "в конец: ${last.length} знаков")
        assertTrue(first.length <= 25, "в начало: ${first.length} знаков")
    }

    @Test
    fun manyInsertsAtSameSpotStillWork() {
        var low = "V"
        val high = "W"
        repeat(200) { low = Positions.between(low, high) }
        assertTrue(low > "V" && low < "W")
    }

    @Test
    fun equalPositionsFromTwoPhonesOrderById() {
        val sorted = listOf("V" to "b-record", "V" to "a-record", "k" to "c").sortedWith { x, y ->
            Positions.compare(x.first, x.second, y.first, y.second)
        }
        assertEquals(listOf("a-record", "b-record", "c"), sorted.map { it.second })
    }

    @Test
    fun forIndexSkipsTieGroup() {
        val sorted = listOf("F", "V", "V", "k")
        val position = Positions.forIndex(sorted, 2)
        assertTrue(position > "V" && position < "k")
        assertTrue(Positions.forIndex(sorted, 0) < "F")
        assertTrue(Positions.forIndex(sorted, 4) > "k")
        assertEquals("V", Positions.forIndex(emptyList(), 0))
    }

    @Test
    fun rejectsBadInput() {
        assertFailsWith<IllegalArgumentException> { Positions.between("k", "F") }
        assertFailsWith<IllegalArgumentException> { Positions.between("V0", null) }
        assertFailsWith<IllegalArgumentException> { Positions.between("V", "V") }
    }
}
