package com.akenory.semsovet.core.gifts

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WishFiltersTest {
    private val plaid = Wish("p", "Плед", "a", price = Price(3000), category = "Дом")
    private val phones = Wish("h", "Наушники", "b", price = Price(10_000, 15_000), category = "Техника")
    private val book = Wish("b", "Книга", "c", category = "Книги и хобби")
    private val mug = Wish("m", "Кружка", "d", price = Price(800), category = "Дом")
    private val list = listOf(plaid, phones, book, mug)

    private fun titles(filter: WishFilter, secrets: Map<String, WishSecret> = emptyMap()) =
        WishFilters.apply(list, secrets, filter).map { "${it.number}.${it.wish.title}" }

    @Test
    fun filtersKeepOwnerNumbers() {
        assertEquals(listOf("1.Плед", "2.Наушники", "3.Книга", "4.Кружка"), titles(WishFilter()))
        assertEquals(listOf("1.Плед", "4.Кружка"), titles(WishFilter(category = "Дом")))
        // Без цены под предел не попадает; вилка — по нижней цене.
        assertEquals(listOf("1.Плед", "4.Кружка"), titles(WishFilter(price = PriceLimit.UP_TO_3K)))
        assertEquals(listOf("1.Плед", "2.Наушники", "4.Кружка"), titles(WishFilter(price = PriceLimit.UP_TO_10K)))
    }

    @Test
    fun sorts() {
        val secrets = mapOf("b" to WishSecret(voters = listOf("x", "y")), "m" to WishSecret(voters = listOf("x")))
        assertEquals(listOf("3.Книга", "4.Кружка", "1.Плед", "2.Наушники"), titles(WishFilter(sort = WishSort.VOTES), secrets))
        assertEquals(listOf("4.Кружка", "1.Плед", "2.Наушники", "3.Книга"), titles(WishFilter(sort = WishSort.CHEAPER)))
        assertEquals(listOf("2.Наушники", "1.Плед", "4.Кружка", "3.Книга"), titles(WishFilter(sort = WishSort.PRICIER)))
    }

    @Test
    fun familyCategories() {
        assertEquals(Wishes.CATEGORIES, WishFilters.categories(emptyMap()))
        val own = WishFilters.add(WishFilters.rename(Wishes.CATEGORIES, "Вещи", "Одежда"), "Рыбалка")
        val settings = WishFilters.field(own)
        assertEquals("Одежда", WishFilters.categories(settings).first())
        assertEquals("Рыбалка", WishFilters.categories(settings).last())
        assertFalse("Дом" in WishFilters.categories(WishFilters.field(WishFilters.remove(own, "Дом"))))
        assertEquals("Сад" to null, WishFilters.checkName("  Сад ", own))
        assertEquals(WishFilters.CATEGORY_TAKEN, WishFilters.checkName("одежда", own).second)
        assertNull(WishFilters.checkName("", own).first)
        // Чипы над списком — только встречающиеся, в порядке семьи; чужие — в конце.
        assertEquals(listOf("Техника", "Дом", "Книги и хобби"), WishFilters.shownCategories(list, Wishes.CATEGORIES))
        assertEquals(listOf("Дом", "Книги и хобби", "Техника"), WishFilters.shownCategories(list, listOf("Дом")))
        assertTrue(WishFilters.hasPrices(list))
    }
}
