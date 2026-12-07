package com.akenory.semsovet.ui.gifts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.gifts.GiftReminders
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Alarm
import com.akenory.semsovet.ui.components.LocalPhone
import kotlinx.datetime.TimeZone

/**
 * Напоминания о поводах (02-gifts п. 2.7, шаг 2.9): за 14 дней до ДР и праздников — «ДР Ани через 14 дней».
 * Ставит сам телефон на ближайшие 90 дней и пересчитывает при каждом открытии и правке дат; выключили в «Ещё» —
 * снимает все. Сводка новых желаний и «взял на себя» требуют фонового обмена — вместе с пушами (шаг 1.9б).
 */
@Composable
fun GiftReminderPlanner(session: Session, account: Account, clock: () -> Long, zone: TimeZone) {
    val phone = LocalPhone.current
    val familyState by session.family.state.collectAsState()
    val on by session.reminders.collectAsState()
    val familyKey = account.personId to familyState?.family?.id
    val profiles by remember(familyKey) { session.family.profiles() }.collectAsState(emptyMap())
    val ownDates by remember(familyKey) { session.family.ownDates() }.collectAsState(emptyList())
    val settings by remember(familyKey) { session.family.settings() }.collectAsState(emptyMap())
    val names = familyState?.family?.members.orEmpty().filter { !it.left }.associate { it.id to it.name }
    val today = Dates.day(clock(), zone)
    val alarms = if (!on || familyState?.family == null) {
        emptyList()
    } else {
        GiftReminders.plan(account.personId, ImportantDates.all(names, profiles, settings, ownDates, today), names, today)
            .map { Alarm(it.id, GiftReminders.at(it, zone), it.title, it.text) }
    }
    LaunchedEffect(alarms) { phone.remind(alarms) }
}
