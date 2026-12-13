package com.akenory.semsovet.core.home

import com.akenory.semsovet.core.family.DateKind
import com.akenory.semsovet.core.family.ImportantDate
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.shop.ShopItem
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TodayTest {
    private val today = LocalDate(2026, 12, 13)
    private val now = 1_000_000_000L
    private val people = mapOf("pasha" to "Паша", "anya" to "Аня", "tema" to "Тёма")

    private fun birthday(id: String, month: Int, day: Int) =
        ImportantDate("birthday-$id", "День рождения · ${people[id]}", LocalDate(1990, month, day), yearly = true, personId = id, kind = DateKind.BIRTHDAY)

    private fun input(
        me: String = "pasha",
        dates: List<ImportantDate> = emptyList(),
        products: List<ShopItem> = emptyList(),
        wants: List<Want> = emptyList(),
        days: List<MenuDay> = emptyList(),
        wishes: Map<String, List<Wish>> = emptyMap(),
        secrets: Map<String, Map<String, WishSecret>> = emptyMap(),
    ) = TodayInput(me, people, dates, today, now, products, wants, days, wishes, secrets)

    @Test
    fun emptyFamilyHasNoCards() {
        assertTrue(Today.cards(input()).isEmpty())
    }

    @Test
    fun occasionWithLeaderButNotForHimself() {
        val wishes = mapOf("anya" to listOf(Wish("w1", "Наушники", "a"), Wish("w2", "Шарф", "b")))
        val secrets = mapOf("anya" to mapOf("w2" to WishSecret(voters = listOf("pasha", "tema"))))
        val card = Today.occasion(input(dates = listOf(birthday("anya", 12, 19)), wishes = wishes, secrets = secrets))!!
        assertEquals("ДР · Аня", card.title)
        assertEquals("Шарф", card.leader)
        assertEquals(2, card.votes)
        assertTrue(card.whenText.endsWith("через 6 дней"))
        // Сама Аня свой ДР на Главной не видит.
        assertNull(Today.occasion(input(me = "anya", dates = listOf(birthday("anya", 12, 19)))))
        // Дальше месяца — не показываем.
        assertNull(Today.occasion(input(dates = listOf(birthday("anya", 3, 1)))))
    }

    @Test
    fun shopShowsNeededOnly() {
        val items = listOf(ShopItem("1", "Молоко"), ShopItem("2", "Хлеб", need = false), ShopItem("3", "Сыр"))
        assertEquals(TodayCard.Shop(2, listOf("Молоко", "Сыр")), Today.shop(input(products = items)))
        assertNull(Today.shop(input(products = listOf(ShopItem("2", "Хлеб", need = false)))))
    }

    @Test
    fun menuPrefersDinnerAndNamesWantAuthor() {
        val want = Want("t", "Печёночный торт", "pasha", 1)
        val day = MenuDay(today, mapOf(Meal.BREAKFAST to Dish("Сырники"), Meal.DINNER to Dish("Печёночный торт", wantId = "t")))
        assertEquals(TodayCard.Menu(Meal.DINNER, "Печёночный торт", "Паша"), Today.menu(input(wants = listOf(want), days = listOf(day))))
        val breakfast = MenuDay(today, mapOf(Meal.BREAKFAST to Dish("Сырники")))
        assertEquals(TodayCard.Menu(Meal.BREAKFAST, "Сырники", null), Today.menu(input(days = listOf(breakfast))))
        assertNull(Today.menu(input(days = listOf(MenuDay(today.minusDay(), mapOf(Meal.DINNER to Dish("Суп")))))))
    }

    @Test
    fun freshWantsFromOthersForADay() {
        val wants = listOf(
            Want("1", "Блинчики", "tema", now - 1000),
            Want("2", "Плов", "pasha", now - 1000),
            Want("3", "Суп", "anya", now - 2L * 24 * 60 * 60 * 1000),
        )
        assertEquals(TodayCard.Fresh(listOf("Тёма хочет блинчики")), Today.fresh(input(wants = wants)))
    }

    @Test
    fun greetingByHour() {
        assertEquals("Доброе утро, Паша", Today.greeting(8, "Паша"))
        assertEquals("Добрый вечер", Today.greeting(19, null))
        assertEquals("Доброй ночи, Аня", Today.greeting(2, "Аня"))
    }

    private fun LocalDate.minusDay() = LocalDate.fromEpochDays(toEpochDays() - 1)
}
