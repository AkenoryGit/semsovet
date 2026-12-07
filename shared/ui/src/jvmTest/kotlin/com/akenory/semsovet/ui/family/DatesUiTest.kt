package com.akenory.semsovet.ui.family

import androidx.compose.ui.test.performTextClearance
import com.akenory.semsovet.core.gifts.WishFilters
import com.akenory.semsovet.ui.gifts.CATEGORY_FIELD_TAG
import com.akenory.semsovet.ui.gifts.categoryTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Holiday
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.more.FAMILY_ROW_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «Важные даты» (шаг 1.10а, 01-family п. 1.5): праздники, свои даты, ближайшие сверху; праздники выключаются. */
@OptIn(ExperimentalTestApi::class)
class DatesUiTest {
    private fun ComposeUiTest.openFamily() {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithTag(FAMILY_ROW_TAG).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(DATES_ROW_TAG)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.inSheet(text: String) {
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
    }

    /** Сегодня у тестового телефона — вт 22.12.2026. */
    @Test
    fun adultAddsOwnDate() = runComposeUiTest {
        val phone = TestPhone()
        phone.server.addMember(phone.home!!, "Тёма", Role.CHILD)
        showApp(phone)
        openFamily()
        onNodeWithTag(DATES_ROW_TAG).performScrollTo().performClick()
        // Праздники включены сразу, ближайший — Новый год.
        waitForText("чт 31.12 · через 9 дней")
        onNodeWithText("8 марта").assertExists()

        onNodeWithText("Добавить дату").performClick()
        inSheet("Сохранить")
        waitForText("Напишите, что за дата — до 60 знаков")
        onNodeWithText("Дата — как 22.08.2015").assertExists()
        onNodeWithTag(DATE_TITLE_FIELD_TAG).performTextInput("Годовщина свадьбы")
        onNodeWithTag(DATE_FIELD_TAG).performTextInput("22.08.2015")
        inSheet("Сохранить")

        waitForText("вс 22.08 · через 243 дня")
        val saved = runBlocking { phone.session.family.ownDates().first() }.single()
        assertEquals("Годовщина свадьбы", saved.title)
        assertEquals(null, saved.personId)
        assertTrue(saved.yearly)

        // Своя дата правится и удаляется; праздник — нет (у него нет шторки).
        onNodeWithTag(dateTag(saved.id)).performClick()
        inSheet("Удалить дату")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Годовщина свадьбы")).fetchSemanticsNodes().isEmpty() }
        assertEquals(emptyList(), runBlocking { phone.session.family.ownDates().first() })
    }

    @Test
    fun holidaySwitchesOff() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        openFamily()
        onNodeWithText("Настройки семьи").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(holidayTag(Holiday.FEB_23))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(holidayTag(Holiday.FEB_23)).assertIsOn()
        onNodeWithTag(holidayTag(Holiday.FEB_23)).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { phone.session.family.settings().first() }[Holiday.FEB_23.field] == "false" }
        onNodeWithTag(holidayTag(Holiday.FEB_23)).assertIsOff()

        runOnIdle { assertTrue(phone.back.press(), "«Назад» — в «Семью»") }
        onNodeWithTag(DATES_ROW_TAG).performScrollTo().performClick()
        waitForText("Новый год")
        onNodeWithText("23 февраля").assertDoesNotExist()
    }

    /** Категории желаний (шаг 2.5): взрослый переименовывает и добавляет — список общий для семьи. */
    @Test
    fun wishCategories() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        openFamily()
        onNodeWithText("Настройки семьи").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(categoryTag("Вещи"))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(categoryTag("Вещи")).performScrollTo().performClick()
        waitForText("Категория")
        onNodeWithTag(CATEGORY_FIELD_TAG).performTextClearance()
        onNodeWithTag(CATEGORY_FIELD_TAG).performTextInput("Одежда")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(categoryTag("Одежда"))).fetchSemanticsNodes().isNotEmpty() }

        onNodeWithText("Добавить категорию").performScrollTo().performClick()
        waitForText("Новая категория")
        onNodeWithTag(CATEGORY_FIELD_TAG).performTextInput("дом")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText(WishFilters.CATEGORY_TAKEN)
        onNodeWithTag(CATEGORY_FIELD_TAG).performTextClearance()
        onNodeWithTag(CATEGORY_FIELD_TAG).performTextInput("Рыбалка")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) {
            WishFilters.categories(runBlocking { phone.session.family.settings().first() }).last() == "Рыбалка"
        }
        assertEquals("Одежда", WishFilters.categories(runBlocking { phone.session.family.settings().first() }).first())
    }
}
