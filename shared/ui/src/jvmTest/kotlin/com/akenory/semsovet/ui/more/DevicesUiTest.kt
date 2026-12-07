package com.akenory.semsovet.ui.more

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.Folded
import com.akenory.semsovet.ui.PASHA
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.Unfolded
import com.akenory.semsovet.ui.components.BACK_TAG
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.family.DEVICES_ROW_TAG
import com.akenory.semsovet.ui.shell.DETAIL_PANE_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** «Мои телефоны» в «Ещё → Семья» (шаги 1.7а, 1.8а): список, выход на потерянном и на своём, 401, «Назад», разложенный Fold. */
@OptIn(ExperimentalTestApi::class)
class DevicesUiTest {
    private fun ComposeUiTest.openDevices() {
        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithTag(FAMILY_ROW_TAG).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(DEVICES_ROW_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(DEVICES_ROW_TAG).performClick()
        waitForText("Этот телефон")
    }

    private fun ComposeUiTest.confirmInSheet(text: String) {
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performClick()
    }

    @Test
    fun listShowsPhonesAndSignsOutLostOne() = runComposeUiTest {
        val phone = TestPhone()
        val iphone = phone.server.otherPhone(PASHA, "iPhone · iOS 26.1", hoursAgo = 30)
        showApp(phone)

        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithText(PASHA).assertExists()
        openDevices()

        onNodeWithText("Samsung SM-F976B").assertExists()
        onNodeWithText("iPhone · был на связи вчера").assertExists()

        onNodeWithText("Выйти на этом телефоне").performClick()
        onNodeWithText("Выйти на «iPhone · iOS 26.1»?").assertExists()
        confirmInSheet("Выйти")

        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(deviceTag(iphone.id))).fetchSemanticsNodes().isEmpty() }
        assertFalse(phone.server.signedIn(iphone.token))
        onNodeWithTag(SHEET_TAG).assertDoesNotExist()
        onNodeWithText("Этот телефон").assertExists()
    }

    @Test
    fun cancelInSheetKeepsPhone() = runComposeUiTest {
        val phone = TestPhone()
        val iphone = phone.server.otherPhone(PASHA, "iPhone · iOS 26.1")
        showApp(phone)
        openDevices()

        onNodeWithText("Выйти на этом телефоне").performClick()
        runOnIdle { assertTrue(phone.back.press(), "«Назад» закрывает шторку") }
        onNodeWithTag(SHEET_TAG).assertDoesNotExist()
        onNodeWithText("Мои телефоны").assertExists()

        onNodeWithText("Выйти на этом телефоне").performClick()
        confirmInSheet("Отмена")
        onNodeWithTag(SHEET_TAG).assertDoesNotExist()
        assertTrue(phone.server.signedIn(iphone.token))
    }

    @Test
    fun ownLogoutWipesAndShowsLogin() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        openDevices()

        onNode(hasText("Выйти") and hasAnyAncestor(hasTestTag(SHEET_TAG)).not()).performClick()
        onNodeWithText("Выйти на этом телефоне?").assertExists()
        confirmInSheet("Выйти")

        waitForText("Получить код")
        assertNull(phone.box.read(Session.TOKEN))
        assertTrue(phone.server.devices.isEmpty(), "сервер забыл токен")
    }

    @Test
    fun signedOutElsewhereShowsLogin() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        waitForIdle()
        // С другого телефона этот вывели из «Мои телефоны».
        phone.server.devices.clear()

        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        onNodeWithTag(FAMILY_ROW_TAG).performClick()

        waitForText("Получить код")
        assertNull(phone.box.read(Session.TOKEN))
    }

    @Test
    fun backGoesFromDevicesToFamilyToMoreThenHome() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        openDevices()

        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithTag(DEVICES_ROW_TAG).assertExists()
        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithTag(FAMILY_ROW_TAG).assertExists()
        onNodeWithTag(tabTag(Tab.MORE)).assertIsSelected()

        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithTag(tabTag(Tab.HOME)).assertIsSelected()
        runOnIdle { assertFalse(phone.back.press(), "с Главной «Назад» закрывает приложение") }

        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        runOnIdle { assertTrue(phone.back.press()) }
        onNodeWithTag(tabTag(Tab.HOME)).assertIsSelected()
    }

    @Test
    fun unfoldedOpensOnRightAndFoldingKeepsList() = runComposeUiTest {
        val phone = TestPhone()
        var size by mutableStateOf(Unfolded)
        showApp(phone, size = { size })

        openDevices()
        onNode(hasText("Этот телефон") and hasAnyAncestor(hasTestTag(DETAIL_PANE_TAG))).assertExists()
        onNode(hasTestTag(BACK_TAG) and hasAnyAncestor(hasTestTag(DETAIL_PANE_TAG))).assertDoesNotExist()

        size = Folded
        waitForIdle()

        onNodeWithText("Этот телефон").assertExists()
        onNodeWithTag(BACK_TAG).assertExists()
        assertEquals(1, phone.server.requests.count { it.url.encodedPath == "/auth/devices" }, "список не перезапрашивался")
    }
}
