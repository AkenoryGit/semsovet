package com.akenory.semsovet.ui.home

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Holiday
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.shop.SHOP_ADD_TAG
import com.akenory.semsovet.ui.waitForText
import androidx.compose.ui.test.assertIsSelected
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import kotlin.test.Test

/** Главная «Сегодня» (шаг 6.1, 06-home п. 6.1): пустая семья — «Пока тихо», потом карточки покупок и ужина. */
@OptIn(ExperimentalTestApi::class)
class HomeUiTest {
    @Test
    fun quietThenCards() = runComposeUiTest {
        val phone = TestPhone()
        // Праздники выключены, иначе в декабре на Главной сразу «Новый год».
        runBlocking { Holiday.entries.forEach { phone.session.family.setHoliday(it, false) } }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(HOME_QUIET_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("С чего начать").assertExists()

        val today = Dates.day(phone.server.now, TimeZone.UTC)
        runBlocking {
            phone.session.shop.save(ShopLists.PRODUCTS, null, ShopItem(ShopItems.idFor("Молоко"), "Молоко"))
            phone.session.menu.setDish(today, Meal.DINNER, Dish("Плов"))
        }
        waitForText("Продукты — 1")
        waitForText("Ужин · Плов")
        onNodeWithTag(HOME_QUIET_TAG).assertDoesNotExist()

        // Нажатие по карточке — во вкладку раздела.
        onNodeWithTag(HOME_SHOP_TAG).performClick()
        onNodeWithTag(tabTag(Tab.SHOP)).assertIsSelected()
        onNodeWithTag(SHOP_ADD_TAG).assertExists()
    }
}
