package com.akenory.semsovet.core.family

import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.format.Plural
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** Размер в профиле (01-family п. 1.4): поле записи, подпись и единица. */
enum class SizeKind(val field: String, val title: String, val unit: String? = null) {
    CLOTHES("size_clothes", "Одежда"),
    SHOES("size_shoes", "Обувь"),
    JEANS("size_jeans", "Джинсы"),
    RING("size_ring", "Кольцо"),
    HEIGHT("height", "Рост", "см"),
}

/**
 * Профиль человека (01-family п. 1.4, шаг 1.10): запись `profile` в области `family`, id записи — id человека,
 * поэтому видят его все в семье, родственники тоже. Имя и роль — в составе семьи на сервере, не здесь.
 * Фото вместо буквы — с файлами (шаг 2.2).
 */
data class Profile(
    val birthday: LocalDate? = null,
    val sizes: Map<SizeKind, String> = emptyMap(),
    /** День, когда размеры правили: «на 05.12.2026». */
    val sizesAt: LocalDate? = null,
    val loves: String? = null,
    val dontGive: String? = null,
) {
    val isEmpty: Boolean get() = birthday == null && sizes.isEmpty() && loves == null && dontGive == null
}

/** Правила профиля: поля записи, проверка ввода, подписи. Экраны ничего не считают сами. */
object Profiles {
    const val ENTITY = "profile"
    const val BIRTHDAY = "birthday"
    const val SIZES_AT = "sizes_at"
    const val LOVES = "loves"
    const val DONT_GIVE = "dont_give"

    /** «Люблю» и «не дарить» — короткие строки. */
    const val LINE_MAX = 120

    /** Размер — «122–128», «31», «42/44». */
    const val SIZE_MAX = 12

    /** Через сколько напомнить ребёнку обновить размеры. */
    val SIZES_REMIND = DatePeriod(months = 6)

    const val DATE_WRONG = "Дата — как 14.03.2019"
    const val DATE_FUTURE = "Этот день ещё не наступил"

    /** Профиль из полей записи; испорченное поле — как пустое. */
    fun parse(fields: Map<String, String?>): Profile = Profile(
        birthday = fields[BIRTHDAY]?.let(::isoDate),
        sizes = SizeKind.entries.mapNotNull { kind -> fields[kind.field]?.takeIf { it.isNotBlank() }?.let { kind to it } }.toMap(),
        sizesAt = fields[SIZES_AT]?.let(::isoDate),
        loves = fields[LOVES]?.takeIf { it.isNotBlank() },
        dontGive = fields[DONT_GIVE]?.takeIf { it.isNotBlank() },
    )

    /** Все поля записи — для сравнения в [changes]. */
    fun fields(profile: Profile): Map<String, String?> = buildMap {
        put(BIRTHDAY, profile.birthday?.toString())
        SizeKind.entries.forEach { put(it.field, profile.sizes[it]) }
        put(SIZES_AT, profile.sizesAt?.toString())
        put(LOVES, profile.loves)
        put(DONT_GIVE, profile.dontGive)
    }

    /** Что изменилось: в очередь отправки уходят только эти поля, чужие правки других полей не затираются. */
    fun changes(before: Profile, after: Profile): Map<String, String?> {
        val old = fields(before)
        return fields(after).filter { (field, value) -> old[field] != value }
    }

    /**
     * Новые размеры: пустые клетки — стёрты, лишние пробелы убраны, длиннее [SIZE_MAX] — обрезаны.
     * Что-то поменялось — дата размеров [today].
     */
    fun withSizes(profile: Profile, input: Map<SizeKind, String>, today: LocalDate): Profile {
        val sizes = input.mapValues { it.value.trim().take(SIZE_MAX) }.filterValues { it.isNotEmpty() }
        return if (sizes == profile.sizes) profile else profile.copy(sizes = sizes, sizesAt = today)
    }

    /** Строка «люблю» или «не дарить»: пустая — null. */
    fun line(text: String): String? = text.trim().replace(Regex("\\s+"), " ").take(LINE_MAX).ifEmpty { null }

    /**
     * Дата рождения из поля ввода «14.03.2019» (можно «14.3.2019», «14/03/2019»). Пустое поле — `Ok(null)`.
     * Ошибка — текст под полем.
     */
    fun birthday(text: String, today: LocalDate): BirthdayInput {
        if (text.isBlank()) return BirthdayInput.Ok(null)
        val date = Dates.parse(text) ?: return BirthdayInput.Wrong(DATE_WRONG)
        return if (date > today) BirthdayInput.Wrong(DATE_FUTURE) else BirthdayInput.Ok(date)
    }

    /** Полных лет на [today]. */
    fun age(birthday: LocalDate, today: LocalDate): Int {
        val before = (today.month.ordinal to today.day) < (birthday.month.ordinal to birthday.day)
        return today.year - birthday.year - if (before) 1 else 0
    }

    /** «7 лет · ДР 14.03»; младше года — только «ДР 14.03». */
    fun ageLine(birthday: LocalDate, today: LocalDate): String {
        val age = age(birthday, today)
        val dr = "ДР ${two(birthday.day)}.${two(birthday.month.ordinal + 1)}"
        return if (age < 1) dr else "${Plural.count(age, "год", "года", "лет")} · $dr"
    }

    /** «на 05.12.2026» — с какого дня размеры. */
    fun sizesDate(date: LocalDate): String = "на ${Dates.full(date)}"

    /** Ребёнку — мягкое напоминание обновить размеры: «через полгода, 05.06.2027». */
    fun sizesReminder(sizesAt: LocalDate): LocalDate = sizesAt.plus(SIZES_REMIND)

    /** Пора напомнить обновить размеры ребёнка. */
    fun sizesOutdated(profile: Profile, role: Role, today: LocalDate): Boolean =
        role == Role.CHILD && profile.sizesAt != null && sizesReminder(profile.sizesAt) <= today

    /** Значение размера с единицей: «126 см». */
    fun sizeText(kind: SizeKind, value: String): String = if (kind.unit != null) "$value ${kind.unit}" else value

    /** Для поля ввода: «14.03.2019». */
    fun birthdayText(date: LocalDate?): String = date?.let(Dates::full).orEmpty()

    private fun isoDate(text: String): LocalDate? = runCatching { LocalDate.parse(text) }.getOrNull()

    private fun two(n: Int) = n.toString().padStart(2, '0')

    private operator fun Pair<Int, Int>.compareTo(other: Pair<Int, Int>): Int = compareValuesBy(this, other, { it.first }, { it.second })
}

/** Разобранная дата рождения из поля ввода. */
sealed interface BirthdayInput {
    data class Ok(val date: LocalDate?) : BirthdayInput

    data class Wrong(val message: String) : BirthdayInput
}
