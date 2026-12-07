package com.akenory.semsovet.ui.login

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.net.FakeServer
import com.akenory.semsovet.ui.Folded
import com.akenory.semsovet.ui.PASHA
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.Unfolded
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Вход на телефоне (шаг 1.7а, макеты 0.4): почта, код из письма, ошибки, «Назад», разложенный Fold. */
@OptIn(ExperimentalTestApi::class)
class LoginUiTest {
    private fun ComposeUiTest.askCode(phone: TestPhone, email: String = " Pasha@Example.com") {
        onNodeWithTag(EMAIL_TAG).performTextInput(email)
        onNodeWithText("Получить код").performClick()
        waitForText("Код из письма")
    }

    @Test
    fun emailThenCodeSignsIn() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)
        onNodeWithText("Пароля нет — пришлём код из 6 цифр").assertExists()

        askCode(phone)

        onNodeWithText(PASHA, substring = true).assertTextContains("Код действует 10 минут.", substring = true)
        onNodeWithText("Отправить снова через 1:00").assertExists()
        assertEquals(listOf(PASHA), phone.server.letters)

        onNodeWithTag(CODE_TAG).performTextInput(FakeServer.CODE)

        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        assertNotNull(phone.box.read(Session.TOKEN))
        assertEquals("Samsung SM-F976B", phone.server.devices.single().name)
    }

    @Test
    fun wrongCodeShowsServerTextAndClearsCells() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)
        askCode(phone)

        onNodeWithTag(CODE_TAG).performTextInput("000000")

        waitForText("Неверный код. Осталось попыток: 4")
        onNodeWithTag(CODE_TAG).assertTextContains("", substring = false)
        onNodeWithTag(TAB_BAR_TAG).assertDoesNotExist()
    }

    @Test
    fun pastedCodeWithSpaceWorks() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)
        askCode(phone)

        onNodeWithTag(CODE_TAG).performTextInput("481 516")

        waitUntil(timeoutMillis = 5_000) { phone.box.read(Session.TOKEN) != null }
    }

    @Test
    fun wrongEmailIsNotSent() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)

        onNodeWithTag(EMAIL_TAG).performTextInput("pasha@")
        onNodeWithText("Получить код").performClick()

        waitForText("Проверьте адрес почты")
        assertTrue(phone.server.requests.isEmpty())
    }

    @Test
    fun resendCountsDownThenSendsAgain() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)
        askCode(phone)

        mainClock.advanceTimeBy(18_000)
        onNodeWithText("Отправить снова через 0:42").assertExists()

        mainClock.advanceTimeBy(43_000)
        onNodeWithText("Отправить снова").performClick()

        waitUntil(timeoutMillis = 5_000) { phone.server.letters.size == 2 }
        waitForText("Отправить снова через 1:00")
    }

    @Test
    fun tooOftenCountsDown() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        phone.server.tooManyFor = 42
        showApp(phone)

        onNodeWithTag(EMAIL_TAG).performTextInput(PASHA)
        onNodeWithText("Получить код").performClick()

        waitForText("Слишком часто — попробуйте через 42 секунды")
        mainClock.advanceTimeBy(20_000)
        onNodeWithText("Слишком часто — попробуйте через 22 секунды").assertExists()
    }

    @Test
    fun backAndChangeEmailReturnToEmail() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        showApp(phone)
        askCode(phone)

        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithText("Получить код").assertExists()
        onNodeWithTag(EMAIL_TAG).assertTextContains("Pasha@Example.com", substring = true)
        runOnIdle { assertFalse(phone.back.press(), "с почты «Назад» закрывает приложение") }

        onNodeWithText("Получить код").performClick()
        waitForText("Код из письма")
        onNodeWithText("Изменить почту").performClick()
        onNodeWithText("Получить код").assertExists()
    }

    @Test
    fun unfoldedShowsMarkLeftAndKeepsEmailWhenFolded() = runComposeUiTest {
        val phone = TestPhone(signedIn = false)
        var size by mutableStateOf(Unfolded)
        showApp(phone, size = { size })

        onNodeWithTag(LOGIN_WIDE_TAG).assertExists()
        onNodeWithText("Вход").assertExists()
        onNodeWithTag(EMAIL_TAG).performTextInput(PASHA)

        size = Folded
        waitForIdle()

        onNodeWithTag(LOGIN_WIDE_TAG).assertDoesNotExist()
        onNodeWithTag(EMAIL_TAG).assertTextContains(PASHA)
    }

    @Test
    fun oldVersionAsksToUpdate() = runComposeUiTest {
        val phone = TestPhone()
        phone.server.minVersion = AppVersion(0, 2, 0)
        showApp(phone, platform = Platform.IOS)

        waitForText("Обновите Семсовет")
        onNodeWithText("Обновите Семсовет до версии 0.2.0 или новее").assertExists()
        onNodeWithText("Новая версия — в приложении TestFlight.").assertExists()
        assertNotNull(phone.box.read(Session.TOKEN), "вход сохранён")

        phone.server.minVersion = null
        onNodeWithText("Проверить снова").performClick()

        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
    }
}
