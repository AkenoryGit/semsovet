package com.akenory.semsovet.ui.family

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.data.net.childLoginLink
import com.akenory.semsovet.data.net.familyFor
import com.akenory.semsovet.data.net.inviteLink
import com.akenory.semsovet.data.net.lastInviteLink
import com.akenory.semsovet.ui.PASHA
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.components.QR_TAG
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.more.FAMILY_ROW_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Семья на телефоне (шаг 1.8а): новая семья, приглашение по ссылке, роли и права, удаление из семьи. */
@OptIn(ExperimentalTestApi::class)
class FamilyUiTest {
    private fun ComposeUiTest.openFamily() {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithTag(FAMILY_ROW_TAG).performClick()
        waitForText("Семья Ивановых", substring = true)
    }

    private fun ComposeUiTest.inSheet(text: String) {
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performClick()
    }

    private fun ComposeUiTest.waitForTabs() {
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun newPersonCreatesFamily() = runComposeUiTest {
        val phone = TestPhone(family = false)
        showApp(phone)
        waitForText("Создать семью")
        onNodeWithTag(TAB_BAR_TAG).assertDoesNotExist()

        onNodeWithTag(PERSON_NAME_TAG).performTextInput("Паша")
        onNodeWithTag(FAMILY_NAME_TAG).performTextInput("Семья Ивановых")
        onNodeWithText("Создать семью").performClick()

        waitForTabs()
        assertEquals("Семья Ивановых", phone.server.families.single().name)
    }

    @Test
    fun invitedJoinsByPastedMessage() = runComposeUiTest {
        val phone = TestPhone(family = false)
        val petrovs = phone.server.familyFor("anya@example.com", "Семья Петровых", "Аня")
        val anya = phone.server.people.getValue("anya@example.com")
        val link = phone.server.inviteLink(petrovs, Role.ADULT, anya)
        showApp(phone)
        waitForText("Вставить ссылку")

        onNodeWithText("Вставить ссылку").performClick()
        onNodeWithTag(JOIN_LINK_TAG).performTextInput("Аня зовёт вас в Семсовет: $link")
        inSheet("Продолжить")
        waitForText("Аня зовёт вас в «Семью Петровых»")
        onNodeWithTag(NAME_FIELD_TAG).performTextInput("Паша")
        inSheet("Войти в семью")

        waitForTabs()
        val pasha = phone.server.people.getValue(PASHA)
        assertEquals(petrovs.id, pasha.familyId)
        assertEquals("Паша", pasha.name)
    }

    @Test
    fun inviteSharesLinkAndCanBeCancelled() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        openFamily()

        onNodeWithText("Пригласить").performClick()
        inSheet("Родственник")
        inSheet("Создать приглашение")
        waitForText("Приглашение для родственника")
        inSheet("Поделиться ссылкой")
        assertEquals(phone.server.lastInviteLink(), phone.actions.shared)

        runOnIdle { assertTrue(phone.back.press(), "«Назад» закрывает шторку") }
        waitForText("Ждут ответа")
        onNodeWithText("Отменить").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Ждут ответа")).fetchSemanticsNodes().isEmpty() }
        assertTrue(phone.server.invites.isEmpty())
    }

    @Test
    fun relativeCannotInvite() = runComposeUiTest {
        val phone = TestPhone(family = false)
        val family = phone.server.familyFor("anya@example.com", "Семья Ивановых", "Аня")
        phone.server.addMember(family, "Паша", Role.RELATIVE, email = PASHA)
        showApp(phone)
        openFamily()

        onNodeWithText("Вы · родственник · подарки и доступные машины").assertExists()
        onNodeWithText("Пригласить").assertDoesNotExist()
        onNodeWithText("Добавить без приложения").assertDoesNotExist()
        onNodeWithText("Мои телефоны").assertExists()
    }

    @Test
    fun adultRemovesMemberWhoStaysAsLeft() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", Role.ADULT, email = "anya@example.com")
        showApp(phone)
        openFamily()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(memberTag(anya.id))).fetchSemanticsNodes().isNotEmpty() }

        onNodeWithTag(memberTag(anya.id)).performClick()
        waitForText("Удалить из семьи")
        onNodeWithText("Удалить из семьи").performClick()
        inSheet("Удалить")

        // Экран человека остаётся: он «вышел», его желания у семьи; теперь можно удалить и данные.
        waitForText("Вышел из семьи")
        onNodeWithText("Удалить его данные").assertExists()
        assertTrue(anya.left)
    }

    @Test
    fun childLoginShowsQrWithCountdown() = runComposeUiTest {
        val phone = TestPhone()
        val tema = phone.server.addMember(phone.home!!, "Тёма", Role.CHILD)
        showApp(phone)
        openFamily()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(memberTag(tema.id))).fetchSemanticsNodes().isNotEmpty() }

        onNodeWithTag(memberTag(tema.id)).performClick()
        onNodeWithText("Войти на его телефоне").performClick()

        waitForText("Код действует ещё 10:00")
        onNodeWithTag(QR_TAG).assertExists()
        assertEquals(1, phone.server.invites.count { it.login && it.personId == tema.id })

        mainClock.advanceTimeBy(10 * 60_000L + 2_000)
        waitForText("Код устарел")
        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithText("Войти на его телефоне").assertExists()
    }

    @Test
    fun childSignsInByScanningQr() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        val family = phone.server.familyFor("anya@example.com", "Семья Ивановых", "Аня")
        val tema = phone.server.addMember(family, "Тёма", Role.CHILD)
        phone.actions.qr = phone.server.childLoginLink(family, tema, phone.server.people.getValue("anya@example.com"))
        showApp(phone)
        waitForText("Войти по QR-коду")

        onNodeWithText("Войти по QR-коду").performClick()

        waitForTabs()
        assertEquals(tema.id, (phone.session.state.value as SessionState.SignedIn).account.personId)
        assertTrue(tema.hasApp)
    }

    @Test
    fun childInviteJoinsWithoutEmail() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        val family = phone.server.familyFor("anya@example.com", "Семья Ивановых", "Аня")
        val link = phone.server.inviteLink(family, Role.CHILD, phone.server.people.getValue("anya@example.com"))
        showApp(phone)
        waitForText("Войти по QR-коду")

        // Открыли semsovet://i/<код> со страницы приглашения.
        phone.links.open(link.replace("https://semsovet.planovo-app.ru/", "semsovet://"))
        waitForText("Аня зовёт вас в «Семью Ивановых»")
        onNodeWithTag(NAME_FIELD_TAG).performTextInput("Тёма")
        inSheet("Войти в семью")

        waitForTabs()
        assertEquals(listOf("Аня", "Тёма"), phone.session.family.state.value!!.family!!.members.map { it.name })
    }

    @Test
    fun adultInviteWaitsForEmailLogin() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        val family = phone.server.familyFor("anya@example.com", "Семья Ивановых", "Аня")
        phone.actions.qr = phone.server.inviteLink(family, Role.ADULT, phone.server.people.getValue("anya@example.com"))
        showApp(phone)
        waitForText("Войти по QR-коду")

        onNodeWithText("Войти по QR-коду").performClick()
        waitForText("Войдите по своей почте — после входа приглашение откроется само.")
        inSheet("Понятно")
        assertTrue(phone.links.link.value != null, "ссылка ждёт входа")
    }

    @Test
    fun scannedInviteOpensJoinWhenNoFamily() = runComposeUiTest {
        val phone = TestPhone(family = false)
        val family = phone.server.familyFor("anya@example.com", "Семья Петровых", "Аня")
        phone.actions.qr = phone.server.inviteLink(family, Role.ADULT, phone.server.people.getValue("anya@example.com"))
        showApp(phone)
        waitForText("Сканировать QR-код")

        onNodeWithText("Сканировать QR-код").performClick()

        waitForText("Аня зовёт вас в «Семью Петровых»")
        onNodeWithTag(NAME_FIELD_TAG).performTextInput("Паша")
        inSheet("Войти в семью")
        waitForTabs()
    }

    /**
     * Клавиатура в шторке убирается (жалоба с iPhone: шторка «Войти в семью» под клавиатурой, а убрать её
     * нечем): «Готово» на клавиатуре и нажатие по пустому месту шторки. Нажатие по самому полю его не сбрасывает.
     */
    @Test
    fun keyboardHidesInSheet() = runComposeUiTest {
        showApp(TestPhone(family = false))
        waitForText("Вставить ссылку")
        onNodeWithText("Вставить ссылку").performClick()

        val field = onNodeWithTag(JOIN_LINK_TAG)
        field.performClick()
        field.assertIsFocused()
        inSheet("Ссылка-приглашение")
        field.assertIsNotFocused()

        field.performClick()
        field.assertIsFocused()
        field.performImeAction()
        field.assertIsNotFocused()
        onNodeWithTag(SHEET_TAG).assertExists()
    }
}
