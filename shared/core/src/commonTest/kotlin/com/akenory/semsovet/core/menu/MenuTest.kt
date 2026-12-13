package com.akenory.semsovet.core.menu

import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WantsTest {
    private val today = LocalDate(2026, 12, 14) // понедельник

    @Test
    fun createCleansName() {
        val want = Wants.create("  печёночный   торт ", "pasha", 100, id = "w1")!!
        assertEquals("Печёночный торт", want.name)
        assertEquals("pasha", want.author)
        assertNull(Wants.create("   ", "pasha", 100))
    }

    @Test
    fun plusIsOwnFieldAndAuthorNeedsNone() {
        val want = Wants.create("Блины", "pasha", 100, id = "w1")!!
        assertEquals(want, Wants.togglePlus(want, "pasha"))
        val plus = Wants.togglePlus(want, "anya")
        assertEquals(listOf("pasha", "anya"), plus.wanters)
        assertEquals(mapOf("plus_anya" to "true"), Wants.changes(want, plus))
        // Снять «+1» — поле очищается, остальное не трогаем.
        assertEquals(mapOf("plus_anya" to null), Wants.changes(plus, Wants.togglePlus(plus, "anya")))
    }

    @Test
    fun roundTrip() {
        val want = Want("w1", "Блины", "pasha", 100, "На завтрак", "https://example.org", setOf("anya", "tema"))
        val fields = Wants.fields(want)
        assertEquals(want, Wants.parse("w1", fields))
    }

    @Test
    fun sortFreshAndByPlus() {
        val a = Want("a", "Борщ", "pasha", 100)
        val b = Want("b", "Блины", "anya", 200)
        val c = Want("c", "Торт", "anya", 50, plus = setOf("pasha", "tema"))
        val cooked = Want("d", "Плов", "anya", 300, cookedAt = 400)
        assertEquals(listOf("b", "a", "c"), Wants.active(listOf(a, b, c, cooked), WantSort.FRESH).map { it.id })
        assertEquals(listOf("c", "b", "a"), Wants.active(listOf(a, b, c, cooked), WantSort.PLUS).map { it.id })
        assertEquals(listOf("d"), Wants.history(listOf(a, cooked)).map { it.id })
        assertEquals(null, Wants.restore(cooked).cookedAt)
    }

    @Test
    fun plannedOnThursdayShowsDay() {
        // Проверка раздела: хотелку поставили в меню на четверг — у автора «в меню на чт».
        val want = Want("w1", "Печёночный торт", "pasha", 100)
        val thursday = LocalDate(2026, 12, 17)
        val days = listOf(MenuDay(thursday, mapOf(Meal.DINNER to Dish("Печёночный торт", wantId = "w1"))))
        val status = Wants.status(want, days, today)
        assertEquals(WantStatus.Planned(thursday), status)
        assertEquals("в меню на чт", Wants.statusText(status, today))
        assertEquals("в меню завтра", Wants.statusText(WantStatus.Planned(LocalDate(2026, 12, 15)), today))
        assertEquals("в меню сегодня", Wants.statusText(WantStatus.Planned(today), today))
        // Прошедший день — снова ждёт.
        assertEquals(WantStatus.Open, Wants.status(want, listOf(MenuDay(LocalDate(2026, 12, 10), days[0].dishes)), today))
        assertEquals("приготовлено", Wants.statusText(Wants.status(Wants.cook(want, 5), days, today), today))
    }
}

class MenuDaysTest {
    private val monday = LocalDate(2026, 12, 14)

    @Test
    fun weekStartsOnMonday() {
        assertEquals(monday, MenuDays.weekStart(LocalDate(2026, 12, 20)))
        assertEquals(monday, MenuDays.weekStart(monday))
        assertEquals(LocalDate(2026, 12, 20), MenuDays.week(monday).last())
        assertEquals("14.12–20.12", MenuDays.weekTitle(monday))
    }

    @Test
    fun parseAndCells() {
        val fields = MenuDays.cell(Meal.DINNER, Dish("Плов", wantId = "w1")) + MenuDays.cell(Meal.BREAKFAST, Dish("Каша"))
        val day = MenuDays.parse("2026-12-14", fields)!!
        assertEquals(Dish("Плов", wantId = "w1"), day.dishes[Meal.DINNER])
        assertEquals(Dish("Каша"), day.dishes[Meal.BREAKFAST])
        assertNull(MenuDays.parse("вчера", fields))
        assertEquals(Meal.DINNER to Dish("Плов", wantId = "w1"), MenuDays.todayDish(day))
        assertEquals(mapOf("lunch" to null, "lunch_want" to null, "lunch_recipe" to null, "lunch_by" to null), MenuDays.cell(Meal.LUNCH, null))
    }

    @Test
    fun repeatLastWeekCopiesAndClears() {
        val prev = MenuDay(LocalDate(2026, 12, 7), mapOf(Meal.DINNER to Dish("Плов")))
        val now = MenuDay(LocalDate(2026, 12, 15), mapOf(Meal.LUNCH to Dish("Суп")))
        val edits = MenuDays.repeatLastWeek(monday, listOf(prev, now))
        assertEquals(setOf(monday, LocalDate(2026, 12, 15)), edits.keys)
        assertEquals("Плов", edits.getValue(monday)["dinner"])
        assertEquals(null, edits.getValue(LocalDate(2026, 12, 15))["lunch"])
        assertTrue("lunch" in edits.getValue(LocalDate(2026, 12, 15)))
    }

    @Test
    fun clearWeekTouchesOnlyThisWeek() {
        val prev = MenuDay(LocalDate(2026, 12, 7), mapOf(Meal.DINNER to Dish("Плов")))
        val now = MenuDay(LocalDate(2026, 12, 16), mapOf(Meal.LUNCH to Dish("Суп"), Meal.DINNER to Dish("Котлеты")))
        val edits = MenuDays.clearWeek(monday, listOf(prev, now))
        assertEquals(setOf(LocalDate(2026, 12, 16)), edits.keys)
        assertEquals(setOf("lunch", "lunch_want", "lunch_recipe", "lunch_by", "dinner", "dinner_want", "dinner_recipe", "dinner_by"), edits.values.first().keys)
    }

    @Test
    fun snackIsOptional() {
        assertEquals(listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER), Meal.of(snack = false))
        assertEquals(Meal.SNACK, Meal.of(snack = true)[2])
    }
}

class RecipesTest {
    @Test
    fun buildCleansLines() {
        val recipe = Recipes.build(null, "печёночный торт", "", "Печень говяжья — 500 г\n\n  Молоко — 1 стакан \nСоль", "Смешать", "anya", 10, id = "r1")!!
        assertEquals("Печёночный торт", recipe.name)
        assertEquals(listOf("Печень говяжья — 500 г", "Молоко — 1 стакан", "Соль"), recipe.ingredients)
        assertEquals(recipe, Recipes.parse("r1", Recipes.fields(recipe)))
        assertNull(Recipes.build(null, " ", "", "", "", "anya", 10))
    }

    @Test
    fun ingredientLines() {
        assertEquals(Ingredient("Печень говяжья", "500 г"), Ingredients.parse("Печень говяжья — 500 г"))
        assertEquals(Ingredient("Сахар", "2 ст. л."), Ingredients.parse("сахар: 2 ст. л."))
        assertEquals(Ingredient("Соль", ""), Ingredients.parse("• соль"))
        assertEquals(Ingredient("Молоко", "2 стакана"), Ingredients.parse("молоко 2 стакана"))
        assertNull(Ingredients.parse("   "))
    }

    @Test
    fun toShopWithoutDuplicates() {
        // Проверка раздела: ингредиенты рецепта уходят в «Продукты» без дублей.
        val recipe = Recipe("r1", "Торт", ingredients = listOf("Молоко — 1 л", "Яйца — 3 шт", "Мука — 200 г", "молоко"))
        val milk = ShopItem(ShopItems.idFor("Молоко"), "Молоко", "dairy", need = true)
        val eggs = ShopItem(ShopItems.idFor("Яйца"), "Яйца", "dairy", need = false, boughtAt = 5)
        val plan = Ingredients.plan(recipe, listOf(milk, eggs))
        assertEquals(listOf("Молоко", "Яйца", "Мука"), plan.map { it.ingredient.name })
        assertEquals(listOf(false, true, true), plan.map { it.checked })

        val edits = Ingredients.toShop(plan.map { it.ingredient }, listOf(milk, eggs), "anya")
        // Молоко уже нужно — не трогаем; яйца были куплены — снова нужны; муки не было — новый товар.
        assertEquals(listOf("Яйца", "Мука"), edits.map { it.second.name })
        assertEquals(eggs, edits[0].first)
        assertTrue(edits.all { it.second.need && it.second.addedBy == "anya" })
        assertNull(edits[1].first)
        assertEquals("3 шт", edits[0].second.note)
    }
}
