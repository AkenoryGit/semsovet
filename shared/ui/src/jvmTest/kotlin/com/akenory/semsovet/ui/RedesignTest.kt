package com.akenory.semsovet.ui

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.*
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.data.net.*
import com.akenory.semsovet.ui.garage.Body
import com.akenory.semsovet.ui.garage.shape
import com.akenory.semsovet.ui.more.pinned
import kotlin.test.*

@OptIn(ExperimentalTestApi::class)
class RedesignTest {
    @Test fun tabsSurviveRestartAndRespectRole() {
        val phone = TestPhone()
        phone.session.writeTabs("one", "GARAGE,SHOP,SHOP,GIFTS,MENU")
        val session = phone.server.phone(phone.box)
        val raw = session.readTabs("one")
        assertNull(session.readTabs("two"))
        assertEquals(listOf(Tab.HOME, Tab.GARAGE, Tab.SHOP, Tab.GIFTS, Tab.MORE), pinned(Layout.tabs(null), raw))
        assertEquals(listOf(Tab.GARAGE, Tab.GIFTS, Tab.MORE), pinned(Layout.tabs(Role.RELATIVE), raw))
        session.writeTabs("one", null)
        assertEquals(Layout.tabs(null), pinned(Layout.tabs(null), session.readTabs("one")))
    }

    @Test fun relativeWithOneSharedCar() = runComposeUiTest {
        val phone = TestPhone(family = false)
        val family = phone.server.familyFor("anya@example.com", "Семья", "Аня")
        val person = phone.server.addMember(family, "Паша", Role.RELATIVE, email = PASHA)
        phone.server.garageCars["secret"] = Car("secret", "other", "Скрытый")
        phone.server.garageCars["read"] = Car("read", "other", "Доступный", readers = setOf(person.id), version = 1)
        showApp(phone)
        waitForText("Ещё")
        onNodeWithTag("tab-HOME").assertDoesNotExist()
        onNodeWithTag("tab-MORE").performClick()
        onNodeWithTag("more-shop").assertDoesNotExist()
        onNodeWithTag("more-garage").performClick()
        waitForText("Только просмотр", substring = true)
        onNodeWithText("Скрытый").assertDoesNotExist()
        onNodeWithText("Добавить запись").assertDoesNotExist()
    }

    @Test fun foldRetainsDraft() = runComposeUiTest {
        val phone = TestPhone()
        val size = mutableStateOf(Folded)
        showApp(phone, size = { size.value }, dark = true)
        onNodeWithTag("tab-MORE").performClick()
        onNodeWithTag("more-garage").performClick()
        waitUntil(timeoutMillis = 5000) { onAllNodes(hasText("Добавить автомобиль") and isEnabled()).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("Добавить автомобиль").performClick()
        onNodeWithText("Название автомобиля").performTextInput("Тест ввода")
        runOnIdle { size.value = Unfolded }
        onNodeWithTag("garage-side").assertExists()
        runOnIdle { size.value = Folded }
        onNodeWithTag("garage-side").assertDoesNotExist()
        onNodeWithText("Тест ввода").assertExists()
    }

    @Test fun remindersAndCosts() = runComposeUiTest {
        val phone = TestPhone()
        val person = checkNotNull(phone.session.family.state.value).account.personId
        val car = Car("car", person, "Golf 2006", tasks = listOf(GarageTask("policy", "Страховка", due = "2021-01-01")),
            entries = listOf(ServiceEntry("oil", "Масло", "2026-03-01", cost = 101)), version = 1)
        assertEquals(Body.SEDAN, car.shape())
        assertEquals(Body.SEDAN, car.copy(name = "Другая").shape())
        assertEquals(Body.VAN, car.copy(body = "VAN").shape())
        phone.server.garageCars["car"] = car
        phone.server.garageCars["quiet"] = Car("quiet", person, "Спокойная")
        showApp(phone)
        waitForText("Страховка", substring = true)
        onNodeWithText("Спокойная").assertDoesNotExist()
        onNodeWithTag("garage-policy").performClick()
        waitForText("Напоминание · Страховка")
        onNodeWithText("Назад").performClick()
        onNodeWithText("Расходы").performScrollTo().performClick()
        waitForText("По месяцам")
        onNodeWithText("‹ Назад").performClick()
        waitForText("За этот год расходов нет")
    }
}
