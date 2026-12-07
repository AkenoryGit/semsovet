package com.akenory.semsovet.ui.family

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.DateKind
import com.akenory.semsovet.core.family.Holiday
import com.akenory.semsovet.core.family.ImportantDate
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.OptionCard
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

const val DATES = "dates"
const val DATES_ROW_TAG = "family-dates"
const val DATE_TITLE_FIELD_TAG = "date_title"
const val DATE_FIELD_TAG = "date_date"

fun dateTag(id: String) = "date-$id"

fun holidayTag(holiday: Holiday) = "holiday-${holiday.field}"

/** Что нужно экрану дат: профили (дни рождения), свои даты, настройки семьи (праздники). */
data class DatesData(
    val profiles: Map<String, Profile> = emptyMap(),
    val own: List<ImportantDate> = emptyList(),
    val settings: Map<String, String?> = emptyMap(),
)

/**
 * «Важные даты» (01-family п. 1.5, шаг 1.10а): дни рождения из профилей, включённые праздники и свои даты —
 * ближайшие сверху, «сб 19.12 · через 13 дней». Свои даты добавляют и правят взрослые; главная кнопка —
 * «Добавить дату». Праздники включаются в «Настройках семьи». Напоминания — шаг 2.9.
 */
@Composable
fun DatesScreen(session: Session, account: Account, state: FamilyState?, data: DatesData, today: LocalDate, onBack: (() -> Unit)?) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val family = state?.family
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Важные даты", onBack)
        if (family == null) return@Column
        val canEdit = ImportantDates.canEdit(family.actor(account))
        val people = family.members.filter { !it.left }
        val dates = ImportantDates.all(people.associate { it.id to it.name }, data.profiles, data.settings, data.own, today)
        val list = ImportantDates.upcoming(dates, today)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                    .padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = if (canEdit) 96.dp else Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
            ) {
                if (list.isEmpty()) {
                    Text(
                        "Дат пока нет. Дни рождения появятся из профилей («О себе»), праздники включаются в «Настройках семьи».",
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                        style = SemsovetTheme.type.bodyMedium,
                        color = colors.inkMuted,
                    )
                } else {
                    Group {
                        list.forEach { upcoming ->
                            val date = upcoming.date
                            val editable = canEdit && date.kind == DateKind.OWN
                            ListRow(
                                date.title,
                                ImportantDates.whenText(upcoming),
                                leading = { RowIcon(date.kind.icon) },
                                modifier = Modifier.testTag(dateTag(date.id)),
                                onClick = if (editable) ({ sheets.show { DateSheet(session, people, date) } }) else null,
                            )
                        }
                    }
                    Text(
                        "Дни рождения — из профилей, праздники — в «Настройках семьи».",
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                        style = SemsovetTheme.type.bodySmall,
                        color = colors.inkMuted,
                    )
                }
            }
            if (canEdit) {
                MainButton(
                    "Добавить дату",
                    onClick = { sheets.show { DateSheet(session, people, null) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}

private val DateKind.icon get() = when (this) {
    DateKind.BIRTHDAY -> Icons.Gift
    DateKind.HOLIDAY -> Icons.Star
    DateKind.OWN -> Icons.Calendar
}

/**
 * Своя дата: название, день, «каждый год» или «один раз», для кого — повод для подарка человеку или просто
 * дата. У сохранённой — «Удалить дату».
 */
@Composable
fun ColumnScope.DateSheet(session: Session, people: List<MemberInfo>, date: ImportantDate?) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf(date?.title.orEmpty()) }
    var day by remember { mutableStateOf(date?.date?.let(Dates::full).orEmpty()) }
    var yearly by remember { mutableStateOf(date?.yearly ?: true) }
    var personId by remember { mutableStateOf(date?.personId) }
    var titleError: String? by remember { mutableStateOf(null) }
    var dayError: String? by remember { mutableStateOf(null) }
    SheetTitle(if (date == null) "Новая дата" else "Дата", "Видят все в семье")
    TextInput(
        "Что за дата", title, { title = it; titleError = null },
        placeholder = "Годовщина свадьбы", error = titleError, tag = DATE_TITLE_FIELD_TAG,
    )
    TextInput(
        "Когда", day, { day = it; dayError = null },
        placeholder = "22.08.2015", error = dayError, tag = DATE_FIELD_TAG, words = false,
    )
    OptionCard("Каждый год", "Годовщина, день знакомства", selected = yearly, onClick = { yearly = true })
    OptionCard("Один раз", "Выпускной, переезд", selected = !yearly, onClick = { yearly = false })
    SectionTitle("Для кого")
    OptionCard("Просто дата", "Без подарка", selected = personId == null, onClick = { personId = null })
    people.forEach { member ->
        OptionCard(member.name, "Повод подарить", selected = personId == member.id, onClick = { personId = member.id })
    }
    MainButton("Сохранить", onClick = {
        val name = ImportantDates.title(title)
        val parsed = ImportantDates.date(day)
        titleError = if (name == null) ImportantDates.TITLE_WRONG else null
        dayError = if (parsed == null) ImportantDates.DATE_WRONG else null
        if (name != null && parsed != null) {
            val saved = ImportantDate(date?.id ?: Ids.newId(), name, parsed, yearly, personId, DateKind.OWN)
            scope.launch {
                session.family.saveDate(saved)
                sheets.hide()
            }
        }
    }, modifier = Modifier.fillMaxWidth())
    if (date != null) {
        TextAction("Удалить дату", onClick = {
            scope.launch {
                session.family.deleteDate(date.id)
                sheets.hide()
            }
        }, modifier = Modifier.offset(x = (-12).dp))
    }
}

/** Праздники в датах (настройки семьи): строка-переключатель на каждый. Видны и меняются взрослыми. */
@Composable
fun HolidaySwitches(session: Session, settings: Map<String, String?>) {
    val scope = rememberCoroutineScope()
    SectionTitle("Праздники в важных датах")
    Group {
        Holiday.entries.forEach { holiday ->
            val on = ImportantDates.holidayOn(settings, holiday)
            ListRow(
                holiday.title,
                Dates.dayMonth(LocalDate(2000, holiday.month, holiday.day)),
                leading = { RowIcon(Icons.Star) },
                modifier = Modifier
                    .testTag(holidayTag(holiday))
                    .toggleable(value = on, role = Role.Switch, onValueChange = { scope.launch { session.family.setHoliday(holiday, it) } }),
                trailing = { SwitchMark(on) },
            )
        }
    }
}

/** Переключатель: дорожка 52×32, кружок справа и Кумач — включён. Нажимается вся строка. */
@Composable
internal fun SwitchMark(on: Boolean) {
    val colors = SemsovetTheme.colors
    Box(
        Modifier.padding(end = Spacing.s).size(52.dp, 32.dp).clip(CircleShape).background(if (on) colors.kumach else colors.outline),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) {
        Box(Modifier.padding(4.dp).size(24.dp).clip(CircleShape).background(colors.tile))
    }
}
