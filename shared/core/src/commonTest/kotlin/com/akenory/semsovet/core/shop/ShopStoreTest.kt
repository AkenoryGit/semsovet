package com.akenory.semsovet.core.shop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopStoreTest {
    private val names = mapOf("pasha" to "Паша", "anya" to "Аня")

    private fun item(name: String, need: Boolean = true, by: String? = null, boughtBy: String? = null, note: String = "") =
        ShopItem(ShopItems.idFor(name), name, note = note, need = need, addedBy = by, boughtBy = boughtBy)

    @Test
    fun goingHidesButtonForAnHour() {
        val hour = ShopTrips.HOUR_MS
        val meta = ShopListRecords.parse("products", mapOf(ShopTrips.field("pasha") to "1000", ShopTrips.field("anya") to "500", "going_x" to "bad"))
        assertEquals(mapOf("pasha" to 1000L, "anya" to 500L), meta.going)
        assertFalse(ShopTrips.canGo(meta, "pasha", 1000 + hour - 1))
        assertTrue(ShopTrips.canGo(meta, "pasha", 1000 + hour))
        assertTrue(ShopTrips.canGo(meta, "tema", 1000))
        // Остальные видят, кто в магазине; свежий — первым; через час плашка пропадает.
        assertEquals(listOf("pasha", "anya"), ShopTrips.shoppers(meta, "tema", 1500))
        assertEquals(listOf("anya"), ShopTrips.shoppers(meta, "pasha", 1500))
        assertEquals(listOf("pasha"), ShopTrips.shoppers(meta, "tema", 500 + hour))
        assertTrue(ShopTrips.shoppers(meta, "tema", 1000 + hour).isEmpty())
    }

    @Test
    fun liveNoteTellsWhatOthersDid() {
        val before = listOf(item("Молоко"), item("Хлеб"))
        // Аня добавила сметану с уточнением.
        assertEquals(
            "Аня · добавлено: сметана, 15 %",
            ShopLive.note(before, before + item("Сметана", by = "anya", note = "15 %"), "pasha", names::get),
        )
        // Аня купила молоко и хлеб.
        val bought = listOf(item("Молоко", need = false, boughtBy = "anya"), item("Хлеб", need = false, boughtBy = "anya"))
        assertEquals("Аня · куплено: молоко, хлеб", ShopLive.note(before, bought, "pasha", names::get))
        // Своё не показываем; неизвестный человек — тоже.
        assertNull(ShopLive.note(before, before + item("Сметана", by = "pasha"), "pasha", names::get))
        assertNull(ShopLive.note(before, before + item("Сметана", by = "ghost"), "pasha", names::get))
        assertNull(ShopLive.note(before, before, "pasha", names::get))
        // Больше трёх — «и ещё N»; «Coca-Cola» не становится «coca-Cola».
        val many = listOf("Coca-Cola", "Сыр", "Кефир", "Творог", "Йогурт").map { item(it, by = "anya") }
        assertEquals("Аня · добавлено: Coca-Cola, сыр, кефир и ещё 2", ShopLive.note(emptyList(), many, "pasha", names::get))
    }

    @Test
    fun summaryTextsAndPace() {
        assertEquals("Аня · добавлено в «Продукты»: 3 товара", ShopSummary.added("Аня", 3, "Продукты"))
        assertEquals("Аня · добавлено в «Дача»: 1 товар", ShopSummary.added("Аня", 1, "Дача"))
        assertEquals("Паша идёт в магазин — добавьте, что нужно", ShopSummary.going("Паша"))
        assertTrue(ShopSummary.due(null, 0))
        assertFalse(ShopSummary.due(1_000, 1_000 + ShopSummary.EVERY_MS - 1))
        assertTrue(ShopSummary.due(1_000, 1_000 + ShopSummary.EVERY_MS))
    }
}
