package com.akenory.semsovet.core.shop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopItemsTest {
    private fun item(name: String, section: String = "other", need: Boolean = true, boughtAt: Long = 0) =
        ShopItem(ShopItems.idFor(name), name, section, need = need, boughtAt = boughtAt)

    @Test
    fun sameNameIsSameItem() {
        // Добавили «Молоко» на двух телефонах без связи — одна запись.
        assertEquals(ShopItems.idFor("Молоко"), ShopItems.idFor("  молоко "))
        assertEquals(ShopItems.idFor("Мёд"), ShopItems.idFor("мед"))
        assertNotEquals(ShopItems.idFor("Молоко"), ShopItems.idFor("Молоко овсяное"))
        assertTrue(ShopItems.idFor("Молоко").matches(Regex("i[0-9a-f]{16}")))
    }

    @Test
    fun inputSplitsNameAndNote() {
        assertEquals("Молоко" to "2", ShopItems.input("молоко 2"))
        assertEquals("Сыр" to "300 г", ShopItems.input(" сыр   300 г"))
        assertEquals("Батарейки AA" to "", ShopItems.input("батарейки AA"))
        // Число в начале — часть названия, а не уточнение.
        assertEquals("7 злаков" to "", ShopItems.input("7 злаков"))
        assertNull(ShopItems.input("   "))
    }

    @Test
    fun tapTogglesNeedAndBought() {
        val milk = ShopItems.add(null, "Молоко", "3,2 %", me = "anya")
        assertTrue(milk.need)
        assertEquals("anya", milk.addedBy)
        val bought = ShopItems.toggle(milk, me = "pasha", now = 1_000)
        assertFalse(bought.need)
        assertEquals(1_000, bought.boughtAt)
        // Только изменённые поля уходят обменом.
        assertEquals(mapOf(ShopItems.NEED to "false", ShopItems.BOUGHT_AT to "1000", ShopItems.BOUGHT_BY to "pasha"), ShopItems.changes(milk, bought))
        val again = ShopItems.toggle(bought, me = "pasha", now = 2_000)
        assertTrue(again.need)
        assertEquals("pasha", again.addedBy)
        // Добавили то, что уже было куплено, — та же плитка снова нужна, уточнение — новое.
        val readd = ShopItems.add(bought, "Молоко", "1 л", me = "anya")
        assertEquals(milk.id, readd.id)
        assertEquals("1 л", readd.note)
        assertTrue(readd.need)
    }

    @Test
    fun fieldsRoundTrip() {
        val cheese = ShopItem("i1", "Сыр", "dairy", note = "вот такой", count = 2, need = false, boughtAt = 5, addedBy = "pasha", askedBy = "anya", boughtBy = "anya")
        assertEquals(cheese, ShopItems.parse("i1", ShopItems.fields(cheese)))
        assertEquals("вот такой · 2 шт", cheese.detail)
        val bare = ShopItems.parse("i2", mapOf(ShopItems.NAME to "Хлеб", ShopItems.SECTION to "nowhere"))
        assertEquals(ShopItem("i2", "Хлеб"), bare)
    }

    @Test
    fun tilesGoBySectionsInStoreOrder() {
        val items = listOf(
            item("Яйца", "dairy"), item("Бананы", "veg"), item("Молоко", "dairy"),
            item("Хлеб", "bread", need = false, boughtAt = 3),
        )
        val groups = ShopItems.groups(items)
        assertEquals(listOf("veg", "dairy"), groups.map { it.section.id })
        assertEquals(listOf("Молоко", "Яйца"), groups[1].items.map { it.name })
        // Свой порядок разделов: хлеб и молочное у входа.
        val order = ShopSections.order("dairy,bread,unknown")
        assertEquals(listOf("dairy", "bread", "veg"), order.take(3).map { it.id })
        assertEquals(ShopSections.ALL.size, order.size)
        assertEquals(listOf("dairy", "veg"), ShopItems.groups(items, order).map { it.section.id })
        assertEquals(3, ShopItems.needCount(items))
    }

    @Test
    fun recentKeepsLastThirty() {
        val bought = (1..40).map { item("Товар $it", need = false, boughtAt = it.toLong()) }
        val recent = ShopItems.recent(bought + item("Нужное"))
        assertEquals(ShopItems.RECENT_MAX, recent.size)
        assertEquals("Товар 40", recent.first().name)
        assertEquals("Товар 11", recent.last().name)
    }

    @Test
    fun listNames() {
        assertEquals("Продукты", ShopListRecords.parse(ShopLists.PRODUCTS, null).name)
        assertEquals("Список", ShopListRecords.parse("x", emptyMap()).name)
        assertEquals(ShopListMeta("x", "Дача", ShopListIcons.LEAF), ShopListRecords.parse("x", mapOf("name" to "Дача", "icon" to "leaf")))
        assertEquals(ShopListIcons.CART, ShopListRecords.parse("x", mapOf("icon" to "rocket")).icon)
        assertEquals("К поездке", ShopListRecords.cleanName("  К   поездке "))
        assertNull(ShopListRecords.cleanName(" "))
    }
}
