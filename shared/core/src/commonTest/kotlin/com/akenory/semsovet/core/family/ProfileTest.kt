package com.akenory.semsovet.core.family

import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProfileTest {
    private val today = LocalDate(2026, 12, 5)

    @Test
    fun fieldsBothWays() {
        val profile = Profile(
            birthday = LocalDate(2019, 3, 14),
            sizes = mapOf(SizeKind.CLOTHES to "122–128", SizeKind.HEIGHT to "126"),
            sizesAt = today,
            loves = "динозавры, лего",
            dontGive = "шоколад",
        )
        assertEquals(profile, Profiles.parse(Profiles.fields(profile)))
        assertEquals("2019-03-14", Profiles.fields(profile)[Profiles.BIRTHDAY])
        assertTrue(Profiles.parse(emptyMap()).isEmpty)
        // Испорченное поле — как пустое, приложение не падает.
        assertEquals(null, Profiles.parse(mapOf(Profiles.BIRTHDAY to "вчера")).birthday)
    }

    /** В очередь уходят только изменённые поля: правка размеров на iPhone не затрёт «люблю» с Fold. */
    @Test
    fun onlyChangedFieldsAreSent() {
        val before = Profile(loves = "кофе", sizes = mapOf(SizeKind.SHOES to "42"))
        val after = Profiles.withSizes(before, mapOf(SizeKind.SHOES to " 43 ", SizeKind.RING to ""), today)
        assertEquals(mapOf(SizeKind.SHOES.field to "43", Profiles.SIZES_AT to "2026-12-05"), Profiles.changes(before, after))
        assertEquals(before, Profiles.withSizes(before, mapOf(SizeKind.SHOES to "42"), today), "ничего не поменяли — дата прежняя")
        assertEquals(mapOf(Profiles.LOVES to null), Profiles.changes(before, before.copy(loves = Profiles.line("   "))))
    }

    @Test
    fun birthdayInput() {
        assertEquals(BirthdayInput.Ok(LocalDate(2019, 3, 14)), Profiles.birthday("14.03.2019", today))
        assertEquals(BirthdayInput.Ok(LocalDate(2019, 3, 4)), Profiles.birthday(" 4/3/2019 ", today))
        assertEquals(BirthdayInput.Ok(null), Profiles.birthday("", today))
        assertEquals(BirthdayInput.Wrong(Profiles.DATE_WRONG), Profiles.birthday("31.02.2019", today))
        assertEquals(BirthdayInput.Wrong(Profiles.DATE_WRONG), Profiles.birthday("14 марта", today))
        assertEquals(BirthdayInput.Wrong(Profiles.DATE_WRONG), Profiles.birthday("14.03.19", today))
        assertEquals(BirthdayInput.Wrong(Profiles.DATE_FUTURE), Profiles.birthday("06.12.2026", today))
        assertEquals("14.03.2019", Profiles.birthdayText(LocalDate(2019, 3, 14)))
    }

    @Test
    fun ageAndBirthdayLine() {
        val tema = LocalDate(2019, 3, 14)
        assertEquals(7, Profiles.age(tema, today))
        assertEquals(6, Profiles.age(tema, LocalDate(2026, 3, 13)))
        assertEquals(7, Profiles.age(tema, LocalDate(2026, 3, 14)))
        assertEquals("7 лет · ДР 14.03", Profiles.ageLine(tema, today))
        assertEquals("1 год · ДР 01.12", Profiles.ageLine(LocalDate(2025, 12, 1), today))
        assertEquals("ДР 01.06", Profiles.ageLine(LocalDate(2026, 6, 1), today))
        assertEquals("42 года · ДР 05.12", Profiles.ageLine(LocalDate(1984, 12, 5), today))
    }

    /** Дети растут: через полгода — напомнить обновить размеры; взрослым — нет. */
    @Test
    fun childSizesReminder() {
        val sized = Profile(sizes = mapOf(SizeKind.SHOES to "31"), sizesAt = today)
        assertEquals(LocalDate(2027, 6, 5), Profiles.sizesReminder(today))
        assertEquals("на 05.12.2026", Profiles.sizesDate(today))
        assertFalse(Profiles.sizesOutdated(sized, Role.CHILD, LocalDate(2027, 6, 4)))
        assertTrue(Profiles.sizesOutdated(sized, Role.CHILD, LocalDate(2027, 6, 5)))
        assertFalse(Profiles.sizesOutdated(sized, Role.ADULT, LocalDate(2028, 1, 1)))
        assertEquals("126 см", Profiles.sizeText(SizeKind.HEIGHT, "126"))
        assertEquals("31", Profiles.sizeText(SizeKind.SHOES, "31"))
    }
}
