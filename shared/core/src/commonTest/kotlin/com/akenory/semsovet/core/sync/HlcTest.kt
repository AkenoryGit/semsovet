package com.akenory.semsovet.core.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HlcTest {
    @Test
    fun encodedTextSortsLikeStamps() {
        val stamps = listOf(
            Hlc(1_765_000_000_000, 0, "a"),
            Hlc(1_765_000_000_000, 0, "b"),
            Hlc(1_765_000_000_000, 35, "a"),
            Hlc(1_765_000_000_000, 36, "a"),
            Hlc(1_765_000_000_001, 0, "a"),
            Hlc(99, 0, "z"),
        )
        assertEquals(stamps.sorted().map { it.encode() }, stamps.map { it.encode() }.sorted())
    }

    @Test
    fun decodeReadsEncoded() {
        val stamp = Hlc(1_765_012_345_678, 1234, "pasha-fold")
        assertEquals("001765012345678:00ya:pasha-fold", stamp.encode())
        assertEquals(stamp, Hlc.decode(stamp.encode()))
        assertNull(Hlc.decode("1765:0:a"))
        assertNull(Hlc.decode("001765012345678:00ya:"))
    }

    @Test
    fun tickGrowsEvenWhenClockStandsOrGoesBack() {
        var now = 1000L
        val clock = HlcClock("a", { now })
        val first = clock.tick()
        val second = clock.tick()
        now = 500
        val third = clock.tick()
        assertTrue(first < second && second < third)
        assertEquals(Hlc(1000, 2, "a"), third)
    }

    @Test
    fun editAfterSeeingRemoteBeatsItDespiteLaggingClock() {
        // Часы Нины отстают на три часа, но правка после увиденной чужой — новее её.
        val remote = Hlc(20_000_000, 5, "pasha")
        val clock = HlcClock("nina", { 20_000_000 - 3 * 3_600_000 })
        clock.receive(remote)
        val mine = clock.tick()
        assertTrue(mine > remote)
        assertTrue(clock.tick() > mine)
    }

    @Test
    fun clockResumesFromSavedStamp() {
        val saved = Hlc(5000, 7, "a")
        val clock = HlcClock("a", { 100 }, last = saved)
        assertTrue(clock.tick() > saved)
    }
}
