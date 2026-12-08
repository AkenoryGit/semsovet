package com.akenory.semsovet.core.shop

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShopCatalogTest {
    private fun item(name: String, section: String = "other", need: Boolean = true) =
        ShopItem(ShopItems.idFor(name), name, section, need = need)

    @Test
    fun catalogHasAboutThreeHundredItemsInKnownSections() {
        assertTrue(ShopCatalog.all.size in 280..400, "товаров: ${ShopCatalog.all.size}")
        val sections = ShopSections.ALL.map { it.id }.toSet()
        assertTrue(ShopCatalog.all.all { it.section in sections })
        // Названия не повторяются — иначе один товар попал бы в два раздела.
        assertEquals(ShopCatalog.all.size, ShopCatalog.all.map { ShopCatalog.key(it.name) }.toSet().size)
        assertTrue(ShopCatalog.all.all { it.name.isNotBlank() && it.name.length <= ShopItems.NAME_MAX })
        // Все 60 значков шага 0.6 в деле.
        assertEquals(60, ShopCatalog.all.mapNotNull { it.icon }.toSet().size)
    }

    @Test
    fun findByNameOrFirstWords() {
        assertEquals(CatalogItem("Молоко", "dairy", "milk"), ShopCatalog.find("молоко"))
        assertEquals("home", ShopCatalog.find("батарейки AA")?.section)
        assertEquals("batteries", ShopCatalog.find("Батарейки AA")?.icon)
        assertEquals("Хлеб", ShopCatalog.find("хлеб бородинский свежий")?.name)
        assertEquals("Мёд", ShopCatalog.find("мед")?.name)
        assertEquals(CatalogItem("Огурцы маринованные", "grocery", "canned"), ShopCatalog.find("огурцы маринованные"))
        assertEquals("veg", ShopCatalog.find("огурцы")?.section)
        assertNull(ShopCatalog.find("Соус гриль"))
    }

    @Test
    fun suggestionsStartWithOwnThenCatalog() {
        val history = listOf(item("Молоко безлактозное", "dairy", need = false))
        val s = ShopCatalog.suggest("мол", history, needed = emptySet())
        assertEquals("Молоко безлактозное", s.first().name)
        assertTrue(s.first().mine)
        assertTrue(s.any { it.name == "Молоко" && !it.mine && it.icon == "milk" })
        // Число после названия — уточнение для всех подсказок.
        assertTrue(ShopCatalog.suggest("молоко 2", history, emptySet()).all { it.note == "2" })
        // С введённого начинается второе слово — тоже подсказка, но после.
        val kartofel = ShopCatalog.suggest("карт", emptyList(), emptySet())
        assertEquals("Картофель", kartofel.first().name)
        assertTrue(kartofel.any { it.name == "Молодой картофель" })
        // Уже нужное в списке не подсказывается; пустой ввод — ничего.
        assertTrue(ShopCatalog.suggest("молоко", emptyList(), setOf(ShopItems.idFor("Молоко"))).none { it.name == "Молоко" })
        assertTrue(ShopCatalog.suggest("  ", emptyList(), emptySet()).isEmpty())
        assertTrue(ShopCatalog.suggest("а", emptyList(), emptySet()).size <= 5)
    }

    @Test
    fun ownItemKeepsItsSection() {
        // Свой товар: раздел выбрали один раз — дальше он берётся из истории.
        assertNull(ShopCatalog.sectionFor("Соус гриль", emptyList()))
        assertEquals("grocery", ShopCatalog.sectionFor("соус гриль", listOf(item("Соус гриль", "grocery", need = false))))
        assertEquals("dairy", ShopCatalog.sectionFor("Кефир", emptyList()))
    }

    @Test
    fun sectionsMove() {
        val order = ShopSections.order("bread,veg")
        assertEquals("bread", order.first().id)
        val moved = ShopSections.moved(order, 0, 2)
        assertEquals(listOf("veg", "dairy", "bread"), moved.split(',').take(3))
        assertEquals(ShopSections.ALL.size, ShopSections.order(moved).size)
    }
}
