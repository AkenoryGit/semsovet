package com.akenory.semsovet.ui.shop

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performCustomAccessibilityActionWithLabel
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.data.sync.SyncStatus
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.Unfolded
import com.akenory.semsovet.ui.components.IncomingTabs
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.badgeTag
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Вкладка «Покупки» (шаг 3.1а, 03-shopping п. 3.1–3.2): добавить, отметить, уточнить, новый список и его настройки. */
@OptIn(ExperimentalTestApi::class)
class ShopUiTest {
    private fun items(phone: TestPhone, list: String = ShopLists.PRODUCTS) = runBlocking { phone.session.shop.items(list).first() }

    @Test
    fun addMarkAndRefine() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.SHOP)).performClick()
        waitForText("Напишите выше, что купить: «молоко 2», «хлеб»")

        // «молоко 2» — «Молоко» с уточнением «2»; поле очищается.
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("молоко 2")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        val milk = ShopItems.idFor("Молоко")
        waitUntil(timeoutMillis = 5_000) { items(phone).any { it.id == milk } }
        waitForText("Продукты · 1")
        onNodeWithTag(shopTileTag(milk)).assertExists()
        onNodeWithText("Молочное").assertExists()
        assertEquals("2", items(phone).single().note)

        // Нажали — куплено: плитка ушла в «Недавно купленное», число на чипе пропало.
        onNodeWithTag(shopTileTag(milk)).performClick()
        waitForText("Недавно купленное")
        onNodeWithText("Всё куплено").assertExists()
        assertFalse(items(phone).single().need)

        // Снова «молоко» — тот же товар снова нужен (id от названия), уточнение прежнее.
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("Молоко")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        waitForText("Продукты · 1")
        assertEquals(1, items(phone).size)
        assertTrue(items(phone).single().need)

        // Долгое нажатие: сколько и кто просил.
        onNodeWithTag(shopTileTag(milk)).performTouchInput { longClick() }
        waitForText("Сколько")
        onNodeWithContentDescription("Больше").performClick()
        onNode(hasText("Аня") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        onNode(hasText("Готово") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { items(phone).single().count == 2 }
        assertEquals(anya.id, items(phone).single().askedBy)
        waitForText("2 · 2 шт")

        // Удалить и добавить снова — товар не остаётся скрытым.
        onNodeWithTag(shopTileTag(milk)).performTouchInput { longClick() }
        waitForText("Удалить из списка")
        onNodeWithText("Удалить из списка").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { items(phone).isEmpty() }
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("молоко")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        waitUntil(timeoutMillis = 5_000) { items(phone).size == 1 }
        assertEquals("", items(phone).single().note)
    }

    @Test
    fun newListAndSettings() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        showApp(phone, size = { Unfolded })
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(tabTag(Tab.SHOP))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.SHOP)).performClick()
        waitForText("Продукты")

        // «+ Список»: без названия нельзя; «Дача» только для себя.
        onNodeWithTag(SHOP_NEW_LIST_TAG).performClick()
        waitForText("Новый список")
        onNode(hasText("Создать") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText("Назовите список")
        onNodeWithTag(LIST_NAME_TAG).performTextInput("Дача")
        onNodeWithTag(memberSwitchTag(anya.id)).performScrollTo().performClick()
        onNode(hasText("Создать") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { phone.session.family.state.value?.family?.shopLists.orEmpty().size == 2 }
        val dacha = phone.session.family.state.value!!.family!!.shopLists.last()
        assertEquals(listOf(phone.home.ownerId), dacha.members)
        assertFalse(dacha.everyone)
        waitForText("Дача")
        assertEquals("Дача", runBlocking { phone.session.shop.lists(listOf(dacha.id)).first() }.getValue(dacha.id).name)

        // Новый список выбран: добавленное — в него, не в «Продукты».
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("Удобрения")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        waitUntil(timeoutMillis = 5_000) { items(phone, dacha.id).size == 1 }
        assertTrue(items(phone).isEmpty())

        // Настройки справа: кто видит — только вы; Аню добавили — список снова «вся семья».
        onNodeWithTag(SHOP_SETTINGS_TAG).performClick()
        waitForText("Настройки списка")
        onNodeWithText("вы").assertExists()
        onNodeWithTag(LIST_MEMBERS_TAG).performClick()
        waitForText("Кто видит список")
        onNodeWithTag(memberSwitchTag(anya.id)).performScrollTo().performClick()
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText("Вся семья, кроме родственников")
        assertTrue(dacha.id in phone.home.shopLists)
        assertNull(phone.home.shopLists[dacha.id])

        // Переименовать — запись в области списка.
        onNodeWithTag(LIST_RENAME_TAG).performClick()
        waitForText("Название и значок")
        onNodeWithTag(LIST_NAME_TAG).performTextReplacement("Дача у озера")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText("Дача у озера")

        // Удалить список — снова «Продукты»; у «Продуктов» удаления нет.
        onNodeWithText("Удалить список").performClick()
        onNode(hasText("Удалить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performClick()
        waitUntil(timeoutMillis = 5_000) { phone.session.family.state.value?.family?.shopLists.orEmpty().size == 1 }
        assertFalse(dacha.id in phone.home.shopLists)
        onNodeWithTag(SHOP_SETTINGS_TAG).performClick()
        waitForText("Настройки списка")
        onNodeWithText("Удалить список").assertDoesNotExist()
        onNodeWithTag(shopListTag(dacha.id)).assertDoesNotExist()
        onNodeWithTag(shopListTag(ShopLists.PRODUCTS)).assertExists()
    }

    /** Каталог (шаг 3.2): подсказки, раздел из каталога, свой товар с разделом, порядок разделов. */
    @Test
    fun catalogSuggestionsAndOrder() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.SHOP)).performClick()
        waitForText("Напишите выше, что купить: «молоко 2», «хлеб»")

        // «мол 2» → подсказка «Молоко» с уточнением «2»; товар ложится в «Молочное».
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("мол 2")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(suggestionTag("Молоко"))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(suggestionTag("Молоко")).performClick()
        waitUntil(timeoutMillis = 5_000) { items(phone).size == 1 }
        assertEquals("dairy", items(phone).single().section)
        assertEquals("2", items(phone).single().note)
        waitForText("Молочное")
        onNodeWithTag(suggestionTag("Молоко")).assertDoesNotExist()

        // «батарейки AA» — «Для дома» без вопросов.
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("батарейки AA")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        waitUntil(timeoutMillis = 5_000) { items(phone).size == 2 }
        assertEquals("home", items(phone).first { it.name == "Батарейки AA" }.section)
        waitForText("Для дома")

        // Своего товара нет в каталоге — раздел спрашивают один раз.
        onNodeWithTag(SHOP_ADD_TAG).performTextInput("Соус гриль")
        onNodeWithTag(SHOP_ADD_TAG).performImeAction()
        waitForText("Такого товара нет в каталоге. В какой раздел его класть?")
        onNodeWithTag(sectionTag("grocery")).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { items(phone).first { it.name == "Соус гриль" }.section == "grocery" }
        waitForText("Бакалея")

        // Порядок разделов: «Бакалея» — на одно место выше; «Назад» — в настройки.
        onNodeWithTag(SHOP_SETTINGS_TAG).performClick()
        waitForText("Порядок разделов")
        onNodeWithTag(LIST_ORDER_TAG).performClick()
        waitForText("Потяните за точки справа: сверху — то, что у входа в ваш магазин")
        onNodeWithContentDescription("Перетащить «Бакалея»").performCustomAccessibilityActionWithLabel("Выше")
        waitUntil(timeoutMillis = 5_000) {
            runBlocking { phone.session.shop.lists(listOf(ShopLists.PRODUCTS)).first() }.getValue(ShopLists.PRODUCTS).sections?.startsWith("veg,dairy,meat,grocery,bread") == true
        }
        phone.back.press()
        waitForText("Настройки списка")
        onNodeWithText("Овощи и фрукты, молочное, мясо и рыба…").assertExists()
    }

    @Test
    fun everyCatalogIconIsDrawn() {
        val missing = com.akenory.semsovet.core.shop.ShopCatalog.all.mapNotNull { it.icon }.filter { ProductIcons.of(it) == null }
        assertTrue(missing.isEmpty(), "нет значков: $missing")
        assertNull(ProductIcons.of(null))
    }

    /** В магазине (шаг 3.3): экран не гаснет, «Иду в магазин», чужой поход, живая полоска, нет связи, настройки. */
    @Test
    fun inStore() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        assertFalse(phone.actions.screenOn)
        onNodeWithTag(tabTag(Tab.SHOP)).performClick()
        waitForText("Напишите выше, что купить: «молоко 2», «хлеб»")
        waitUntil(timeoutMillis = 5_000) { phone.actions.screenOn }

        // «Иду в магазин»: кнопка прячется на час, сверху — плашка.
        onNodeWithTag(SHOP_GO_TAG).performClick()
        waitForText("Семья видит, что вы в магазине")
        onNodeWithTag(SHOP_GO_TAG).assertDoesNotExist()
        val meta = runBlocking { phone.session.shop.lists(listOf(ShopLists.PRODUCTS)).first() }.getValue(ShopLists.PRODUCTS)
        assertTrue(phone.home.ownerId in meta.going)

        // Аня пошла в магазин — плашка у Паши.
        runBlocking { phone.session.shop.goShopping(ShopLists.PRODUCTS, anya.id, phone.server.now) }
        waitForText("Аня в магазине — добавьте, что нужно")

        // Аня добавила сметану — живая полоска (время ведёт тест: полоска живёт 4 секунды).
        mainClock.autoAdvance = false
        runBlocking {
            phone.session.shop.save(ShopLists.PRODUCTS, null, ShopItem(ShopItems.idFor("Сметана"), "Сметана", "dairy", note = "15 %", addedBy = anya.id))
        }
        var seen = false
        repeat(60) {
            if (!seen) {
                mainClock.advanceTimeByFrame()
                seen = onAllNodes(hasText("Аня · добавлено: сметана, 15 %")).fetchSemanticsNodes().isNotEmpty()
                if (!seen) Thread.sleep(25)
            }
        }
        assertTrue(seen)
        mainClock.autoAdvance = true

        // Нет связи — плашка, отмечать можно как обычно.
        phone.session.reportSync(SyncStatus.OFFLINE)
        waitForText("Нет связи. Отмечайте как обычно — отправим, когда появится сеть.")

        // На этом телефоне: экран может гаснуть, точек нет.
        onNodeWithTag(SHOP_SETTINGS_TAG).performClick()
        waitForText("На этом телефоне")
        onNodeWithTag(SCREEN_ON_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { !phone.actions.screenOn }
        onNodeWithTag(DOTS_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { !phone.session.shopDots.value }
    }

    /** Число на вкладке и вход из виджета (шаг 3.4). */
    @Test
    fun badgeAndWidgetOpen() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(badgeTag(Tab.SHOP), useUnmergedTree = true).assertDoesNotExist()
        runBlocking {
            phone.session.shop.save(ShopLists.PRODUCTS, null, ShopItem(ShopItems.idFor("Молоко"), "Молоко", "dairy"))
            phone.session.shop.save(ShopLists.PRODUCTS, null, ShopItem(ShopItems.idFor("Хлеб"), "Хлеб", "bread"))
        }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(badgeTag(Tab.SHOP)), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        onNode(hasText("2") and hasAnyAncestor(hasTestTag(badgeTag(Tab.SHOP))), useUnmergedTree = true).assertExists()

        // «+» в виджете открывает «Покупки».
        IncomingTabs.shared.open(Tab.SHOP)
        waitForText("Молоко")
        onNodeWithTag(tabTag(Tab.SHOP)).assertIsSelected()
        assertNull(IncomingTabs.shared.tab.value)
    }
}

