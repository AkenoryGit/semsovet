package com.akenory.semsovet.core.family

import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.format.Plural
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

/** Праздник, который можно включить в настройках семьи (01-family п. 1.5). */
enum class Holiday(val field: String, val title: String, val month: Int, val day: Int) {
    NEW_YEAR("holiday_new_year", "Новый год", 12, 31),
    FEB_23("holiday_feb23", "23 февраля", 2, 23),
    MARCH_8("holiday_march8", "8 марта", 3, 8),
}

/** Откуда дата: день рождения из профиля, праздник или своя. */
enum class DateKind { BIRTHDAY, HOLIDAY, OWN }

/**
 * Важная дата семьи (01-family п. 1.5). [date] — день; у ежегодной год значит только «с какого года» (у дня
 * рождения — год рождения). [personId] — для кого повод (подарок ему); `null` — просто дата.
 */
data class ImportantDate(
    val id: String,
    val title: String,
    val date: LocalDate,
    val yearly: Boolean,
    val personId: String?,
    val kind: DateKind,
)

/** Дата в списке: когда в следующий раз и сколько до неё дней. */
data class Upcoming(val date: ImportantDate, val next: LocalDate, val inDays: Int)

/**
 * Важные даты (шаг 1.10а): свои — записи `important_date` в области `family`, дни рождения — из профилей,
 * праздники — по настройкам семьи (запись `family` с id [SETTINGS_ID]). Напоминания — шаг 2.9.
 */
object ImportantDates {
    const val ENTITY = "important_date"
    const val TITLE = "title"
    const val DATE = "date"
    const val YEARLY = "yearly"
    const val PERSON = "person"

    /** Настройки семьи — одна запись вида `family`. */
    const val SETTINGS_ENTITY = "family"
    const val SETTINGS_ID = "settings"

    const val TITLE_MAX = 60
    const val TITLE_WRONG = "Напишите, что за дата — до 60 знаков"
    const val DATE_WRONG = "Дата — как 22.08.2015"

    /** Свои даты и праздники ведут взрослые (как название семьи); остальные видят список. */
    fun canEdit(actor: Person): Boolean = actor.role == Role.ADULT && !actor.left

    /** Дата из поля ввода «22.08.2015»; не дата — null. */
    fun date(text: String): LocalDate? = Dates.parse(text)

    /** Своя дата из полей записи; удалённая или испорченная — null. */
    fun parse(id: String, fields: Map<String, String?>): ImportantDate? {
        if (fields["deleted"] == "true") return null
        val title = fields[TITLE]?.takeIf { it.isNotBlank() } ?: return null
        val date = fields[DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return ImportantDate(id, title, date, fields[YEARLY] != "false", fields[PERSON]?.takeIf { it.isNotBlank() }, DateKind.OWN)
    }

    /** Поля записи своей даты. */
    fun fields(date: ImportantDate): Map<String, String?> = mapOf(
        TITLE to date.title,
        DATE to date.date.toString(),
        YEARLY to date.yearly.toString(),
        PERSON to date.personId,
    )

    /** Название своей даты: пустое или длиннее [TITLE_MAX] — null. */
    fun title(text: String): String? = text.trim().replace(Regex("\\s+"), " ").takeIf { it.length in 1..TITLE_MAX }

    /** Праздник включён? Пока настройку не трогали — включён. */
    fun holidayOn(settings: Map<String, String?>, holiday: Holiday): Boolean = settings[holiday.field] != "false"

    /**
     * Все даты семьи: дни рождения людей ([people] — id → имя, без вышедших), включённые праздники и свои.
     * День рождения — повод для подарка этому человеку.
     */
    fun all(
        people: Map<String, String>,
        profiles: Map<String, Profile>,
        settings: Map<String, String?>,
        own: List<ImportantDate>,
        today: LocalDate,
    ): List<ImportantDate> = buildList {
        people.forEach { (id, name) ->
            profiles[id]?.birthday?.let { add(ImportantDate("birthday-$id", "День рождения · $name", it, yearly = true, personId = id, kind = DateKind.BIRTHDAY)) }
        }
        Holiday.entries.filter { holidayOn(settings, it) }.forEach {
            add(ImportantDate("holiday-${it.field}", it.title, LocalDate(today.year, it.month, it.day), yearly = true, personId = null, kind = DateKind.HOLIDAY))
        }
        addAll(own)
    }

    /**
     * Ближайший раз, начиная с [today]: ежегодная — в этом году или в следующем (29 февраля в обычный год —
     * 28-го), разовая — она сама, если не прошла. Прошедшая разовая — null.
     */
    fun next(date: ImportantDate, today: LocalDate): LocalDate? {
        if (!date.yearly) return date.date.takeIf { it >= today }
        val thisYear = on(today.year, date.date)
        return if (thisYear >= today) thisYear else on(today.year + 1, date.date)
    }

    /** Список «Важные даты»: ближайшие сверху, прошедшие разовые не показываем. */
    fun upcoming(dates: List<ImportantDate>, today: LocalDate): List<Upcoming> =
        dates.mapNotNull { d -> next(d, today)?.let { Upcoming(d, it, today.daysUntil(it)) } }
            .sortedWith(compareBy({ it.next }, { it.date.title }))

    /** «сегодня», «завтра», «через 2 дня», «через 13 дней». */
    fun inDays(days: Int): String = when (days) {
        0 -> "сегодня"
        1 -> "завтра"
        else -> "через ${Plural.count(days, "день", "дня", "дней")}"
    }

    /** «сб 19.12 · через 13 дней». */
    fun whenText(upcoming: Upcoming): String = "${Dates.short(upcoming.next)} · ${inDays(upcoming.inDays)}"

    /**
     * Ближайший повод подарить [personId] (02-gifts п. 2.1, 2.4): его день рождения, свои даты «для него» и
     * Новый год — он у всех. 23 февраля и 8 марта — не для всех, их человек выбирает сам («Важные даты»).
     */
    fun occasion(personId: String, dates: List<ImportantDate>, today: LocalDate): Upcoming? =
        upcoming(dates.filter { it.personId == personId || it.id == NEW_YEAR_ID }, today).firstOrNull()

    /** «ДР · сб 19.12 · через 13 дней», «Новый год · чт 31.12 · через 9 дней». */
    fun occasionText(upcoming: Upcoming): String {
        val name = if (upcoming.date.kind == DateKind.BIRTHDAY) "ДР" else upcoming.date.title
        return "$name · ${whenText(upcoming)}"
    }

    /** Сколько дней после повода спрашивать «Вам подарили?» и держать «Подарено» в списке (02-gifts п. 2.4). */
    const val RECEIVED_DAYS = 14

    /** Последний раз, не позже [today]: ежегодная — в этом году или в прошлом, разовая — она сама, если прошла. */
    fun previous(date: ImportantDate, today: LocalDate): LocalDate? {
        if (!date.yearly) return date.date.takeIf { it <= today }
        val thisYear = on(today.year, date.date)
        return if (thisYear <= today) thisYear else on(today.year - 1, date.date)
    }

    /** Последний прошедший повод [personId] (те же, что в [occasion]): дата и сколько дней назад. */
    fun lastOccasion(personId: String, dates: List<ImportantDate>, today: LocalDate): Upcoming? =
        dates.filter { it.personId == personId || it.id == NEW_YEAR_ID }
            .mapNotNull { d -> previous(d, today)?.let { Upcoming(d, it, it.daysUntil(today)) } }
            .maxByOrNull { it.next }

    /** Повод прошёл не больше [RECEIVED_DAYS] дней назад — спросить у человека «Вам подарили?». */
    fun justPassed(personId: String, dates: List<ImportantDate>, today: LocalDate): Upcoming? =
        lastOccasion(personId, dates, today)?.takeIf { it.inDays in 0..RECEIVED_DAYS }

    /** «на день рождения», «на Новый год», «на Выпускной». */
    fun onText(date: ImportantDate): String = if (date.kind == DateKind.BIRTHDAY) "на день рождения" else "на ${date.title}"

    private val NEW_YEAR_ID = "holiday-${Holiday.NEW_YEAR.field}"

    private fun on(year: Int, date: LocalDate): LocalDate {
        val month = date.month.ordinal + 1
        return runCatching { LocalDate(year, month, date.day) }.getOrElse { LocalDate(year, month, date.day - 1) }
    }
}
