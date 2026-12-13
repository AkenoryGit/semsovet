package com.akenory.semsovet.core.menu

import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.sync.Ids
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus

/** Приём пищи (04-menu п. 4.2): завтрак, обед, ужин; перекус — если включён. */
enum class Meal(val id: String, val title: String) {
    BREAKFAST("breakfast", "Завтрак"),
    LUNCH("lunch", "Обед"),
    DINNER("dinner", "Ужин"),
    SNACK("snack", "Перекус"),
    ;

    companion object {
        /** Приёмы по порядку дня; перекус — между обедом и ужином, если [snack]. */
        fun of(snack: Boolean): List<Meal> = if (snack) listOf(BREAKFAST, LUNCH, SNACK, DINNER) else listOf(BREAKFAST, LUNCH, DINNER)
    }
}

/**
 * Хотелка (04-menu п. 4.1) — запись `want` в области `menu`. [author] — кто записал, [plus] — кто нажал «+1»
 * (каждый — своё поле `plus_<человек>`, поэтому двое одновременно не спорят), [cookedAt] — приготовлено (в истории).
 * [whenNote] — «на завтрак», «на выходных», «выпечка».
 */
data class Want(
    val id: String,
    val name: String,
    val author: String? = null,
    val createdAt: Long = 0,
    val whenNote: String = "",
    val link: String = "",
    val plus: Set<String> = emptySet(),
    val cookedAt: Long? = null,
) {
    /** Кто хочет: автор и все с «+1», без повторов. */
    val wanters: List<String> get() = (listOfNotNull(author) + plus.sorted()).distinct()
}

/** Где хотелка сейчас: ждёт, стоит в меню на день, приготовлена. */
sealed interface WantStatus {
    data object Open : WantStatus

    data class Planned(val date: LocalDate) : WantStatus

    data class Cooked(val at: Long) : WantStatus
}

enum class WantSort(val title: String) { FRESH("Свежие"), PLUS("По «+1»") }

object Wants {
    const val ENTITY = "want"
    const val NAME = "name"
    const val AUTHOR = "author"
    const val CREATED_AT = "created_at"
    const val WHEN = "when"
    const val LINK = "link"
    const val COOKED_AT = "cooked_at"
    const val PLUS = "plus_"

    const val NAME_MAX = 60
    const val WHEN_MAX = 30
    const val LINK_MAX = 500

    /** Подсказки «когда» в шторке (04-menu п. 4.1). */
    val WHEN_HINTS = listOf("На завтрак", "На выходных", "Выпечка", "На праздник")

    fun parse(id: String, fields: Map<String, String?>): Want = Want(
        id = id,
        name = fields[NAME].orEmpty(),
        author = fields[AUTHOR]?.takeIf { it.isNotBlank() },
        createdAt = fields[CREATED_AT]?.toLongOrNull() ?: 0,
        whenNote = fields[WHEN].orEmpty(),
        link = fields[LINK].orEmpty(),
        plus = fields.filter { (k, v) -> k.startsWith(PLUS) && v == "true" }.keys.mapTo(mutableSetOf()) { it.removePrefix(PLUS) },
        cookedAt = fields[COOKED_AT]?.toLongOrNull(),
    )

    fun fields(want: Want): Map<String, String?> = mapOf(
        NAME to want.name,
        AUTHOR to want.author,
        CREATED_AT to want.createdAt.takeIf { it > 0 }?.toString(),
        WHEN to want.whenNote.ifEmpty { null },
        LINK to want.link.ifEmpty { null },
        COOKED_AT to want.cookedAt?.toString(),
    ) + want.plus.associate { PLUS + it to "true" }

    /** Только изменённые поля; снятый «+1» — поле `plus_<человек>` очищается. */
    fun changes(before: Want?, after: Want): Map<String, String?> {
        val now = fields(after)
        if (before == null) return now.filterValues { it != null }
        val was = fields(before)
        val removed = (before.plus - after.plus).associate { PLUS + it to null }
        return now.filter { (field, value) -> was[field] != value } + removed
    }

    /** Новая хотелка; пустое название — null. */
    fun create(name: String, me: String, now: Long, whenNote: String = "", link: String = "", id: String = Ids.newId()): Want? {
        val clean = clean(name) ?: return null
        return Want(id, clean, me, now, cleanLine(whenNote, WHEN_MAX), link.trim().take(LINK_MAX))
    }

    /** «+1» и снять его. Автор и так хочет — его «+1» не нужен. */
    fun togglePlus(want: Want, me: String): Want =
        if (me == want.author) want else want.copy(plus = if (me in want.plus) want.plus - me else want.plus + me)

    fun cook(want: Want, now: Long): Want = want.copy(cookedAt = now)

    /** Вернуть из истории одним нажатием. */
    fun restore(want: Want): Want = want.copy(cookedAt = null)

    /** Что показывать в списке: не приготовленные, по [sort]. */
    fun active(wants: List<Want>, sort: WantSort): List<Want> {
        val open = wants.filter { it.cookedAt == null && it.name.isNotEmpty() }
        return when (sort) {
            WantSort.FRESH -> open.sortedWith(compareByDescending<Want> { it.createdAt }.thenBy { it.id })
            WantSort.PLUS -> open.sortedWith(compareByDescending<Want> { it.wanters.size }.thenByDescending { it.createdAt }.thenBy { it.id })
        }
    }

    /** История: приготовленное, свежее первым. */
    fun history(wants: List<Want>): List<Want> =
        wants.filter { it.cookedAt != null && it.name.isNotEmpty() }.sortedWith(compareByDescending<Want> { it.cookedAt }.thenBy { it.id })

    /**
     * Статус хотелки: приготовлена — «приготовлено»; стоит в меню сегодня или позже — «в меню на чт» (ближайший день);
     * иначе ждёт.
     */
    fun status(want: Want, days: List<MenuDay>, today: LocalDate): WantStatus {
        want.cookedAt?.let { return WantStatus.Cooked(it) }
        val planned = days.filter { it.date >= today && it.dishes.values.any { d -> d.wantId == want.id } }.minOfOrNull { it.date }
        return if (planned != null) WantStatus.Planned(planned) else WantStatus.Open
    }

    /** «в меню на чт», «в меню сегодня», «приготовлено»; ждёт — null. */
    fun statusText(status: WantStatus, today: LocalDate): String? = when (status) {
        WantStatus.Open -> null
        is WantStatus.Cooked -> "приготовлено"
        is WantStatus.Planned -> when (status.date) {
            today -> "в меню сегодня"
            today.plus(DatePeriod(days = 1)) -> "в меню завтра"
            else -> "в меню на ${Dates.weekday(status.date)}"
        }
    }

    fun clean(name: String): String? = cleanLine(name, NAME_MAX).ifEmpty { null }?.replaceFirstChar { it.uppercaseChar() }

    fun cleanLine(text: String, max: Int): String =
        text.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ").take(max)
}

/** Блюдо в ячейке меню: текстом, из хотелки ([wantId]) или из рецепта ([recipeId]). */
data class Dish(val text: String, val wantId: String? = null, val recipeId: String? = null, val by: String? = null)

/**
 * День меню — запись `menu_day` в области `menu`, id — дата «2026-12-14». Поля — `<приём>`, `<приём>_want`,
 * `<приём>_recipe` и `<приём>_by` (кто поставил: автору хотелки не приходит уведомление о своём же решении).
 */
data class MenuDay(val date: LocalDate, val dishes: Map<Meal, Dish> = emptyMap())

object MenuDays {
    const val ENTITY = "menu_day"
    const val WANT = "_want"
    const val RECIPE = "_recipe"
    const val BY = "_by"

    fun id(date: LocalDate): String = date.toString()

    fun parse(id: String, fields: Map<String, String?>): MenuDay? {
        val date = runCatching { LocalDate.parse(id) }.getOrNull() ?: return null
        val dishes = Meal.entries.mapNotNull { meal ->
            val text = fields[meal.id]?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            meal to Dish(
                text,
                fields[meal.id + WANT]?.takeIf { it.isNotBlank() },
                fields[meal.id + RECIPE]?.takeIf { it.isNotBlank() },
                fields[meal.id + BY]?.takeIf { it.isNotBlank() },
            )
        }.toMap()
        return MenuDay(date, dishes)
    }

    /** Поля ячейки [meal]: блюдо или пусто (null — убрать). */
    fun cell(meal: Meal, dish: Dish?): Map<String, String?> = mapOf(
        meal.id to dish?.text?.let { Wants.cleanLine(it, Wants.NAME_MAX) }?.ifEmpty { null },
        meal.id + WANT to dish?.wantId,
        meal.id + RECIPE to dish?.recipeId,
        meal.id + BY to dish?.by,
    )

    /** Понедельник недели, в которой [date]. */
    fun weekStart(date: LocalDate): LocalDate = date.minus(DatePeriod(days = date.dayOfWeek.ordinal))

    fun week(start: LocalDate): List<LocalDate> = (0 until 7).map { start.plus(DatePeriod(days = it)) }

    /** Дни недели [start] — с пустыми днями, если записи нет. */
    fun weekDays(start: LocalDate, days: List<MenuDay>): List<MenuDay> {
        val byDate = days.associateBy { it.date }
        return week(start).map { byDate[it] ?: MenuDay(it) }
    }

    /**
     * «Повторить прошлую неделю»: каждый день недели [start] — как тот же день неделей раньше. Пустой прошлый день
     * очищает текущий. Только изменённые дни: день → поля.
     */
    fun repeatLastWeek(start: LocalDate, days: List<MenuDay>): Map<LocalDate, Map<String, String?>> {
        val byDate = days.associateBy { it.date }
        return week(start).associateWith { date ->
            val before = byDate[date.minus(DatePeriod(days = 7))]?.dishes.orEmpty()
            val now = byDate[date]?.dishes.orEmpty()
            Meal.entries.filter { before[it] != now[it] }.fold(emptyMap<String, String?>()) { acc, meal -> acc + cell(meal, before[meal]) }
        }.filterValues { it.isNotEmpty() }
    }

    /** «Очистить неделю»: все непустые ячейки недели [start]. */
    fun clearWeek(start: LocalDate, days: List<MenuDay>): Map<LocalDate, Map<String, String?>> {
        val week = week(start).toSet()
        return days.filter { it.date in week && it.dishes.isNotEmpty() }
            .associate { day -> day.date to day.dishes.keys.fold(emptyMap<String, String?>()) { acc, meal -> acc + cell(meal, null) } }
    }

    /** Ужин или что есть сегодня — для Главной: первое непустое из ужина, обеда, завтрака, перекуса. */
    fun todayDish(day: MenuDay?): Pair<Meal, Dish>? =
        listOf(Meal.DINNER, Meal.LUNCH, Meal.BREAKFAST, Meal.SNACK).firstNotNullOfOrNull { meal -> day?.dishes?.get(meal)?.let { meal to it } }

    private val ON_DAY = listOf("понедельник", "вторник", "среду", "четверг", "пятницу", "субботу", "воскресенье")

    /** «на четверг», «на сегодня», «на завтра» — для уведомления автору хотелки. */
    fun onDay(date: LocalDate, today: LocalDate): String = when (date) {
        today -> "на сегодня"
        today.plus(DatePeriod(days = 1)) -> "на завтра"
        else -> "на " + ON_DAY[date.dayOfWeek.ordinal]
    }

    /** «Неделя 14.12–20.12». */
    fun weekTitle(start: LocalDate): String = "${Dates.dayMonth(start)}–${Dates.dayMonth(start.plus(DatePeriod(days = 6)))}"
}
