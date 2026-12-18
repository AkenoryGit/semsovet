package com.akenory.semsovet.ui

import androidx.compose.ui.test.*
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

@OptIn(ExperimentalTestApi::class)
class GarageUiTest {
    @Test fun singleCarOpensDirectly() = runComposeUiTest {
        val phone = TestPhone()
        val account = checkNotNull(phone.session.family.state.value).account
        val car = com.akenory.semsovet.core.wire.Car("golf", account.personId, "Volkswagen Golf V", make = "Volkswagen", model = "Golf V", version = 1)
        phone.server.garageCars[car.id] = car
        showApp(phone, dark = true)
        onNodeWithTag("tab-MORE").performClick()
        waitForText("Гараж")
        onNodeWithTag("more-garage").performClick()
        waitForText("Нужно сделать", substring = true)
        onNodeWithText("Volkswagen Golf").assertExists()
        onNodeWithText("Golf V", substring = true).assertDoesNotExist()
        onNodeWithText("Назад").performClick()
        waitForText("Добавить автомобиль")
        onNodeWithText("Volkswagen Golf").assertExists()
        onNodeWithText("Golf V", substring = true).assertDoesNotExist()
        assertEquals(car, phone.server.garageCars[car.id])
        onNode(hasText("Volkswagen Golf") and isEnabled()).performClick()
        onNodeWithText("Изменить автомобиль и пробег").performScrollTo().performClick()
        onNode(hasText("Golf") and hasSetTextAction()).assertExists()
        onNode(hasText("Golf") and !hasSetTextAction()).assertIsSelected()
        onNodeWithText("Сохранить автомобиль").performScrollTo().performClick()
        waitForText("Нужно сделать", substring = true)
        onNodeWithText("Обновить список").performClick()
        waitForText("Добавить автомобиль")
        onNodeWithText("Volkswagen Golf").assertExists()
        val saved = phone.server.garageCars.getValue(car.id)
        assertEquals("Golf", saved.model)
        assertEquals("Volkswagen Golf", saved.name)
        assertEquals(null, saved.year)
    }

    @Test fun createAndReopen() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        onNodeWithTag("tab-MORE").performClick()
        waitForText("Гараж")
        onNodeWithTag("more-garage").performClick()
        waitForText("Добавить автомобиль")
        waitUntil(timeoutMillis = 5000) { onAllNodes(hasText("Добавить автомобиль") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Добавить автомобиль").performClick()
        onNodeWithText("Название автомобиля").performTextInput("Семейный автомобиль")
        onNodeWithText("Только я").assertExists()
        onNodeWithText("Сохранить автомобиль").performScrollTo().performClick()
        waitForText("Нужно сделать", substring = true)
        val saved = phone.server.garageCars.values.single()
        assertFalse(saved.everyone)
        assertEquals("Семейный автомобиль", saved.name)
        onNodeWithText("Обновить список").performClick()
        val vehicle = hasText(saved.name) and hasText("0 км", substring = true)
        waitUntil(timeoutMillis = 5000) { onAllNodes(vehicle and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNode(vehicle).performClick()
        onNodeWithText("Нужно сделать", substring = true).performScrollTo().performClick()
        onNodeWithText("Добавить дело").performClick()
        onNodeWithText("Что сделать").performTextInput("Масло")
        onNodeWithText("Сохранить дело").performScrollTo().performClick()
        waitForText("Нужно сделать · 1")
        onNodeWithText("Нужно сделать · 1").performScrollTo().performClick()
        onNodeWithText("Выполнено").performClick()
        onNodeWithText("Фактические расходы, ₽").performTextInput("500,25")
        onNodeWithText("Выполнено · Записать в историю").performScrollTo().performClick()
        waitForText("Нужно сделать · 0")
        assertEquals(50025L, phone.server.garageCars.values.single().spent())
    }
}
