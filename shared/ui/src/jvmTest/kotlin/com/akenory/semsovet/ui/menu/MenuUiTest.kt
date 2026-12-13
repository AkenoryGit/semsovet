package com.akenory.semsovet.ui.menu

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.Unfolded
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Вкладка «Меню» (шаг 4, 04-menu): хотелка → в меню → ячейка дня; рецепт → ингредиенты в «Продукты». */
@OptIn(ExperimentalTestApi::class)
class MenuUiTest {
    private fun wants(phone: TestPhone) = runBlocking { phone.session.menu.wants().first() }

    private fun days(phone: TestPhone) = runBlocking { phone.session.menu.days().first() }

    @Test
    fun wantGoesToMenu() = runComposeUiTest {
        val phone = TestPhone()
        val today = Dates.day(phone.server.now, TimeZone.UTC)
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MENU)).performClick()
        onNodeWithTag(MENU_WANTS_TAG).performClick()
        onNodeWithTag(MENU_WANT_ADD_TAG).performTextInput("печёночный торт")
        onNodeWithTag(MENU_WANT_ADD_TAG).performImeAction()
        waitUntil(timeoutMillis = 5_000) { wants(phone).isNotEmpty() }
        val want = wants(phone).single()
        assertEquals("Печёночный торт", want.name)
        waitForText("Хотелки · 1")

        onNodeWithTag(wantPlaceTag(want.id)).performClick()
        onNodeWithTag(placeDayTag(today)).performClick()
        onNodeWithTag(PLACE_SAVE_TAG).performClick()
        waitUntil(timeoutMillis = 5_000) { days(phone).any { it.date == today } }
        val dish = days(phone).single().dishes.getValue(Meal.DINNER)
        assertEquals(want.id, dish.wantId)
        waitForText("в меню сегодня")

        // В неделе ячейка сегодняшнего ужина — с блюдом; её можно убрать.
        onNodeWithTag(MENU_WEEK_TAG).performClick()
        waitForText("Печёночный торт")
        onNodeWithTag(menuCellTag(today, Meal.DINNER)).performScrollTo().performClick()
        onNodeWithTag(DISH_REMOVE_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { days(phone).none { Meal.DINNER in it.dishes } }
    }

    @Test
    fun recipeIngredientsToShop() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone, size = { Unfolded })
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tabTag(Tab.MENU))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MENU)).performClick()
        onNodeWithTag(MENU_RECIPES_TAG).performClick()
        onNodeWithTag(MENU_NEW_RECIPE_TAG).performClick()
        onNodeWithTag(RECIPE_NAME_TAG).performTextInput("сырники")
        onNodeWithTag(RECIPE_INGREDIENTS_TAG).performTextInput("Творог — 500 г\nЯйца — 2\nМука")
        onNodeWithTag(RECIPE_SAVE_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { phone.session.menu.recipes().first() }.isNotEmpty() }
        waitForText("Творог", substring = true)

        onNodeWithTag(INGREDIENTS_TO_SHOP_TAG).performScrollTo().performClick()
        // «Мука» есть дома — снимаем галочку.
        onNode(hasTestTag(ingredientTag("Мука")) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        onNodeWithTag(INGREDIENTS_ADD_TAG).performScrollTo().performClick()
        val shop = { runBlocking { phone.session.shop.items(ShopLists.PRODUCTS).first() } }
        waitUntil(timeoutMillis = 5_000) { shop().size == 2 }
        val curd = shop().single { it.id == ShopItems.idFor("Творог") }
        assertEquals("500 г", curd.note)
        assertTrue(curd.need)
    }
}
