package com.akenory.semsovet.ui.gifts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.gifts.Price
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals

/** Списки семьи (шаг 2.3, 02-gifts п. 2.1): люди с поводом и числом желаний, чужой список, карточка желания. */
@OptIn(ExperimentalTestApi::class)
class FamilyListsUiTest {
    private val s = Money.SPACE

    @Test
    fun othersListsAndWishCard() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        val tema = phone.server.addMember(phone.home, "Тёма", Role.CHILD)
        runBlocking {
            phone.session.gifts.save(anya.id, null, Wish("w1", "Плед", "a", price = Price(3000), links = listOf("ozon.ru/plaid"), category = "Дом", note = "Серый или бежевый"))
            phone.session.gifts.save(anya.id, null, Wish("w2", "Книга", "b"))
            phone.session.gifts.save(tema.id, null, Wish("t1", "", "a"))
        }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        // Сегодня 22.12.2026: у Ани и Тёмы без дат рождения ближайший повод — Новый год.
        waitForText("Новый год · чт 31.12 · через 9 дней · 2 желания")
        onNodeWithText("Новый год · чт 31.12 · через 9 дней · 1 желание").assertExists()

        // Список Ани: она взрослая с телефоном — только смотреть.
        onNodeWithTag(personTag(anya.id)).performClick()
        waitForText("Аня не видит голоса, брони и комментарии")
        onNodeWithText("Желание").assertDoesNotExist()
        onNodeWithText("≈ 3${s}000${s}₽ · Дом").assertExists()
        onNodeWithTag(wishTag("w1")).performClick()
        waitForText("№1 в списке · ≈ 3${s}000${s}₽ · Дом")
        onNodeWithText("Серый или бежевый").assertExists()
        onNodeWithTag(linkTag(0)).assertExists()
        onNodeWithText("ozon.ru").assertExists()
        onNodeWithText("Изменить").assertDoesNotExist()

        // «Назад»: карточка → список Ани → люди.
        phone.back.press()
        waitForText("Аня не видит голоса, брони и комментарии")
        phone.back.press()
        waitForText("Мой список")

        // Тёма — ребёнок: его фото-желание «Новое», взрослый дописывает название.
        onNodeWithTag(personTag(tema.id)).performClick()
        waitForText("Новое")
        onNodeWithText("Без названия").assertExists()
        onNodeWithTag(wishTag("t1")).performClick()
        waitForText("Изменить")
        onNodeWithText("Изменить").performClick()
        waitForText("Желание")
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Самокат")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { phone.session.gifts.wishes(tema.id).first() }.single().title == "Самокат" }
        waitForText("№1 в списке")
        onNodeWithText("Новое").assertDoesNotExist()
        assertEquals("Самокат", runBlocking { phone.session.gifts.wishes(tema.id).first() }.single().title)
    }
}
