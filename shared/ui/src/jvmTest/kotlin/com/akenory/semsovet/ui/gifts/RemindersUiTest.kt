package com.akenory.semsovet.ui.gifts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.more.NOTICE_GIFTS_ROW_TAG
import com.akenory.semsovet.ui.more.NOTICE_SHOP_ROW_TAG
import com.akenory.semsovet.ui.more.REMINDERS_ROW_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

/** Напоминания о поводах (шаг 2.9): ДР Ани 20.01 — напоминание 06.01 в 10:00; в «Ещё» — выключить и включить. */
@OptIn(ExperimentalTestApi::class)
class RemindersUiTest {
    @Test
    fun birthdayReminderAndSwitch() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        runBlocking { phone.session.family.saveProfile(anya.id, Profile(), Profile(birthday = LocalDate(1992, 1, 20))) }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { phone.actions.alarms.any { it.title == "ДР Ани через 14 дней" } }
        val alarm = phone.actions.alarms.single { it.title == "ДР Ани через 14 дней" }
        assertEquals("Пора решить подарок", alarm.text)
        // 06.01.2027 10:00 UTC (часы теста — UTC).
        assertEquals(1_799_229_600_000L, alarm.at)

        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(REMINDERS_ROW_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(REMINDERS_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { phone.actions.alarms.isEmpty() }
        assertEquals(false, phone.session.reminders.value)
        onNodeWithTag(REMINDERS_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { phone.actions.alarms.isNotEmpty() }
    }

    /** Уведомления о новом (шаг 1.9г): «Ещё» — переключатели «о покупках» и «о подарках» на этом телефоне. */
    @Test
    fun noticeSwitches() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.MORE)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(NOTICE_SHOP_ROW_TAG)).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(true, phone.session.noticeShop.value)
        onNodeWithTag(NOTICE_SHOP_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { !phone.session.noticeShop.value }
        onNodeWithTag(NOTICE_GIFTS_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { !phone.session.noticeGifts.value }
        onNodeWithTag(NOTICE_GIFTS_ROW_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { phone.session.noticeGifts.value }
    }
}
