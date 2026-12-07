package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.format.Money

/** Предел цены в чужом списке (02-gifts п. 2.1): «до 3 000» и т. д.; желания без цены под предел не попадают. */
enum class PriceLimit(val max: Long?, val label: String) {
    ANY(null, "Любая цена"),
    UP_TO_3K(3_000, "до ${Money.group(3_000)}"),
    UP_TO_10K(10_000, "до ${Money.group(10_000)}"),
    UP_TO_30K(30_000, "до ${Money.group(30_000)}"),
}

/** Порядок в чужом списке: как у владельца (по умолчанию), по голосам, по цене. */
enum class WishSort(val label: String) {
    OWNER("По порядку"),
    VOTES("По голосам"),
    CHEAPER("Дешевле"),
    PRICIER("Дороже"),
}

/** Что выбрано над чужим списком. */
data class WishFilter(val category: String? = null, val price: PriceLimit = PriceLimit.ANY, val sort: WishSort = WishSort.OWNER)

/** Желание в показанном списке: [number] — его номер у владельца, при любой сортировке. */
data class Numbered(val number: Int, val wish: Wish)

/**
 * Фильтры и сортировки чужого списка и категории семьи (02-gifts п. 2.1–2.2, шаг 2.5). Номер (№1, №2…) —
 * всегда по порядку владельца: «Дешевле» меняет порядок, а не номера.
 */
object WishFilters {
    /** Поле настроек семьи (запись `family/settings`): свои категории, по строке на каждую. */
    const val CATEGORIES_FIELD = "wish_categories"
    const val CATEGORY_MAX = 30
    const val CATEGORIES_MAX = 20
    const val CATEGORY_WRONG = "Название — до 30 знаков"
    const val CATEGORY_TAKEN = "Такая категория уже есть"

    /** [wishes] — по порядку владельца; [secrets] — тайное по желаниям (голоса). */
    fun apply(wishes: List<Wish>, secrets: Map<String, WishSecret>, filter: WishFilter): List<Numbered> {
        val numbered = wishes.mapIndexed { i, w -> Numbered(i + 1, w) }
            .filter { filter.category == null || it.wish.category == filter.category }
            .filter { n -> filter.price.max?.let { max -> n.wish.price?.let { it.min <= max } ?: false } ?: true }
        return when (filter.sort) {
            WishSort.OWNER -> numbered
            WishSort.VOTES -> numbered.sortedWith(compareByDescending<Numbered> { secrets[it.wish.id]?.voters?.size ?: 0 }.thenBy { it.number })
            WishSort.CHEAPER -> numbered.sortedWith(compareBy<Numbered> { it.wish.price == null }.thenBy { it.wish.price?.min ?: 0 }.thenBy { it.number })
            WishSort.PRICIER -> numbered.sortedWith(compareBy<Numbered> { it.wish.price == null }.thenByDescending { it.wish.price?.max ?: 0 }.thenBy { it.number })
        }
    }

    /** Категории для чипов над списком: только те, что в нём есть, в порядке категорий семьи. */
    fun shownCategories(wishes: List<Wish>, family: List<String>): List<String> {
        val used = wishes.mapNotNull { it.category }.toSet()
        return family.filter { it in used } + used.filter { it !in family }.sorted()
    }

    /** Цена есть хоть у одного — предлагать фильтр по цене. */
    fun hasPrices(wishes: List<Wish>): Boolean = wishes.any { it.price != null }

    /** Категории семьи из настроек; своих ещё нет — стартовый набор. */
    fun categories(settings: Map<String, String?>): List<String> =
        settings[CATEGORIES_FIELD]?.split('\n')?.map { it.trim() }?.filter { it.isNotEmpty() }?.distinct()?.takeIf { it.isNotEmpty() }
            ?: Wishes.CATEGORIES

    fun field(categories: List<String>): Map<String, String?> = mapOf(CATEGORIES_FIELD to categories.joinToString("\n"))

    /** Название категории: обрезано, 1–30 знаков; иначе — что не так. */
    fun checkName(name: String, others: List<String>): Pair<String?, String?> {
        val clean = name.trim().replace(Regex("\\s+"), " ")
        return when {
            clean.isEmpty() || clean.length > CATEGORY_MAX -> null to CATEGORY_WRONG
            others.any { it.equals(clean, ignoreCase = true) } -> null to CATEGORY_TAKEN
            else -> clean to null
        }
    }

    fun add(categories: List<String>, name: String): List<String> = (categories + name).take(CATEGORIES_MAX)

    fun rename(categories: List<String>, old: String, new: String): List<String> = categories.map { if (it == old) new else it }

    fun remove(categories: List<String>, name: String): List<String> = categories - name
}
