package com.akenory.semsovet.core.shop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class ShopWidgetDataTest {
    private fun item(name: String, section: String, need: Boolean = true) =
        ShopItem(ShopItems.idFor(name), name, section, need = need)

    private val items = listOf(
        item("Хлеб", "bread"),
        item("Молоко", "dairy"),
        item("Кефир", "dairy"),
        item("Сыр", "dairy", need = false),
    )

    @Test
    fun snapshotFollowsListOrder() {
        // Порядок разделов списка: сначала хлеб, потом молочное; внутри — по алфавиту; купленного нет.
        val meta = ShopListMeta(ShopLists.PRODUCTS, "Продукты", sections = "bread,dairy")
        val snapshot = ShopWidgetData.snapshot(meta, items)
        assertEquals("Продукты", snapshot.title)
        assertEquals(listOf("Хлеб", "Кефир", "Молоко"), snapshot.items.map { it.name })
        assertEquals(ShopItems.idFor("Хлеб"), snapshot.items.first().id)
        // Без записи списка — «Продукты» и порядок по умолчанию.
        assertEquals(ShopLists.PRODUCTS_NAME, ShopWidgetData.snapshot(null, items).title)
    }

    @Test
    fun encodeAndDecode() {
        val snapshot = ShopWidgetData.snapshot(null, items)
        assertEquals(snapshot, ShopWidgetData.decode(ShopWidgetData.encode(snapshot)))
        assertFalse(ShopWidgetData.decode(ShopWidgetData.encode(ShopWidgetData.signedOut))!!.signedIn)
        assertNull(ShopWidgetData.decode("не json"))
        // Новое поле от будущей версии не ломает чтение.
        assertEquals("Дача", ShopWidgetData.decode("""{"title":"Дача","items":[],"extra":1}""")?.title)
    }

    @Test
    fun boughtFromWidgetOnlyStillNeeded() {
        val lines = "${ShopItems.idFor("Молоко")}\n\n${ShopItems.idFor("Молоко")}\n${ShopItems.idFor("Сыр")}\nghost\n"
        assertEquals(listOf("Молоко"), ShopWidgetData.bought(lines, items).map { it.name })
        assertEquals(emptyList(), ShopWidgetData.bought("", items))
    }
}
