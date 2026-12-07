package com.akenory.semsovet.ui.family

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.family.SizeKind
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

/** Профиль (шаг 1.10, 01-family п. 1.4): дата рождения, «люблю» и «не дарить», размеры; кто может править. */
@OptIn(ExperimentalTestApi::class)
class ProfileUiTest {
    private fun ComposeUiTest.openMember(phone: TestPhone, id: String, name: String) {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithTag(FAMILY_ROW_TAG).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(memberTag(id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(memberTag(id)).performClick()
        waitForText(name)
    }

    private fun ComposeUiTest.inSheet(text: String) {
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performClick()
    }

    /** Взрослый заполняет профиль ребёнка: дата рождения даёт «7 лет · ДР 14.03», размеры — с датой. */
    @Test
    fun adultFillsChildProfile() = runComposeUiTest {
        val phone = TestPhone()
        val tema = phone.server.addMember(phone.home!!, "Тёма", Role.CHILD)
        showApp(phone)
        openMember(phone, tema.id, "Тёма")
        onNodeWithTag(SIZES_CARD_TAG).assertDoesNotExist()

        onNodeWithText("О себе").performClick()
        onNodeWithTag(BIRTHDAY_FIELD_TAG).performTextInput("31.02.2019")
        inSheet("Сохранить")
        waitForText("Дата — как 14.03.2019")
        onNodeWithTag(BIRTHDAY_FIELD_TAG).performTextClearance()
        onNodeWithTag(BIRTHDAY_FIELD_TAG).performTextInput("14.03.2019")
        onNodeWithTag(LOVES_FIELD_TAG).performTextInput("динозавры, лего")
        onNodeWithTag(DONT_GIVE_FIELD_TAG).performTextInput("шоколад")
        inSheet("Сохранить")

        waitForText("7 лет · ДР 14.03", substring = true)
        onNodeWithText("Люблю: динозавры, лего").assertExists()
        onNodeWithText("Не дарить: шоколад").assertExists()

        onNodeWithText("Размеры").performClick()
        waitForText("Дети растут быстро: напомним обновить размеры через полгода, 22.06.2027.")
        onNodeWithTag(sizeTag(SizeKind.SHOES)).performTextInput("31")
        onNodeWithTag(sizeTag(SizeKind.HEIGHT)).performTextInput("126")
        inSheet("Сохранить")

        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(SIZES_CARD_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithText("на 22.12.2026").assertExists()
        onNodeWithText("126 см").assertExists()

        // Правка — в базе телефона и в очереди отправки: обмен (шаг 1.9а) отвезёт её семье.
        val saved = runBlocking { phone.session.family.profiles().first() }.getValue(tema.id)
        assertEquals(mapOf(SizeKind.SHOES to "31", SizeKind.HEIGHT to "126"), saved.sizes)
        assertEquals("динозавры, лего", saved.loves)
    }

    /** Профиль взрослого со своим телефоном правит только он сам. */
    @Test
    fun othersAdultProfileIsReadOnly() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", Role.ADULT, email = "anya@example.com")
        showApp(phone)
        openMember(phone, anya.id, "Аня")
        onNodeWithText("О себе").assertDoesNotExist()
        onNodeWithText("Размеры").assertDoesNotExist()
    }
}
