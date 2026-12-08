package com.akenory.semsovet.core.shop

/** Раздел магазина (03-shopping п. 3.2): плитки «нужно купить» собраны по ним. */
data class ShopSection(val id: String, val name: String)

object ShopSections {
    const val OTHER = "other"

    /** Порядок по умолчанию — как в `docs/design/system/products.py`. */
    val ALL = listOf(
        ShopSection("veg", "Овощи и фрукты"),
        ShopSection("dairy", "Молочное"),
        ShopSection("meat", "Мясо и рыба"),
        ShopSection("bread", "Хлеб"),
        ShopSection("grocery", "Бакалея"),
        ShopSection("drinks", "Напитки"),
        ShopSection("chemistry", "Бытовая химия"),
        ShopSection("home", "Для дома"),
        ShopSection("pharmacy", "Аптека"),
        ShopSection(OTHER, "Другое"),
    )

    private val byId = ALL.associateBy { it.id }

    fun of(id: String?): ShopSection = byId[id] ?: byId.getValue(OTHER)

    /**
     * Порядок разделов списка: сохранённый ([saved] — id через запятую) и после него — разделы, которых в нём нет,
     * в порядке по умолчанию. Неизвестные id пропускаются.
     */
    fun order(saved: String?): List<ShopSection> {
        val chosen = saved?.split(',')?.mapNotNull { byId[it.trim()] }?.distinct().orEmpty()
        return chosen + ALL.filter { it !in chosen }
    }

    /** Порядок после перетаскивания раздела с места [from] на [to] — строкой для записи списка (id через запятую). */
    fun moved(order: List<ShopSection>, from: Int, to: Int): String {
        val list = order.toMutableList()
        if (from in list.indices && to in list.indices) list.add(to, list.removeAt(from))
        return list.joinToString(",") { it.id }
    }
}

/**
 * Товар списка: запись `shop_item` в области `shop:<список>`. [need] — нужно купить (плитка Кумачом), иначе — куплено
 * в [boughtAt] и лежит в «Недавно купленном». [note] — уточнение мелко («3,2 %», «2 шт»), [count] — сколько,
 * [addedBy] — чья точка на плитке, [askedBy] — кто просил, [boughtBy] — кто отметил купленным (для живой полоски).
 */
data class ShopItem(
    val id: String,
    val name: String,
    val section: String = ShopSections.OTHER,
    val note: String = "",
    val count: Int = 1,
    val need: Boolean = true,
    val boughtAt: Long = 0,
    val addedBy: String? = null,
    val askedBy: String? = null,
    val boughtBy: String? = null,
) {
    /** Что написать на плитке под названием: уточнение и «2 шт», если больше одного. */
    val detail: String get() = listOfNotNull(note.takeIf { it.isNotEmpty() }, if (count > 1) "$count шт" else null).joinToString(" · ")
}

/** Плитки «нужно купить» одного раздела. */
data class ShopGroup(val section: ShopSection, val items: List<ShopItem>)

object ShopItems {
    const val ENTITY = "shop_item"
    const val NAME = "name"
    const val SECTION = "section"
    const val NOTE = "note"
    const val COUNT = "count"
    const val NEED = "need"
    const val BOUGHT_AT = "bought_at"
    const val ADDED_BY = "added_by"
    const val ASKED_BY = "asked_by"
    const val BOUGHT_BY = "bought_by"

    /** «Недавно купленное» — последние 30 (03-shopping п. 3.2). */
    const val RECENT_MAX = 30
    const val NAME_MAX = 60
    const val NOTE_MAX = 40
    const val COUNT_MAX = 99

    fun parse(id: String, fields: Map<String, String?>): ShopItem = ShopItem(
        id = id,
        name = fields[NAME].orEmpty(),
        section = ShopSections.of(fields[SECTION]).id,
        note = fields[NOTE].orEmpty(),
        count = fields[COUNT]?.toIntOrNull()?.coerceIn(1, COUNT_MAX) ?: 1,
        need = fields[NEED] != "false",
        boughtAt = fields[BOUGHT_AT]?.toLongOrNull() ?: 0,
        addedBy = fields[ADDED_BY]?.takeIf { it.isNotBlank() },
        askedBy = fields[ASKED_BY]?.takeIf { it.isNotBlank() },
        boughtBy = fields[BOUGHT_BY]?.takeIf { it.isNotBlank() },
    )

    fun fields(item: ShopItem): Map<String, String?> = mapOf(
        NAME to item.name,
        SECTION to item.section,
        NOTE to item.note.ifEmpty { null },
        COUNT to item.count.takeIf { it > 1 }?.toString(),
        NEED to item.need.toString(),
        BOUGHT_AT to item.boughtAt.takeIf { it > 0 }?.toString(),
        ADDED_BY to item.addedBy,
        ASKED_BY to item.askedBy,
        BOUGHT_BY to item.boughtBy,
    )

    /** Только изменённые поля: двое отметили разное в одном товаре — не спорят. */
    fun changes(before: ShopItem?, after: ShopItem): Map<String, String?> {
        val now = fields(after)
        if (before == null) return now
        val was = fields(before)
        return now.filter { (field, value) -> was[field] != value }
    }

    /**
     * Номер товара — от названия: «Молоко», добавленное на двух телефонах без связи, — одна запись, а не две.
     * Регистр, «ё» и лишние пробелы не важны. FNV-1a, 64 бита.
     */
    fun idFor(name: String): String {
        var hash = 0xcbf29ce484222325uL
        for (byte in key(name).encodeToByteArray()) {
            hash = (hash xor byte.toUByte().toULong()) * 0x100000001b3uL
        }
        return "i" + hash.toString(16).padStart(16, '0')
    }

    private fun key(name: String): String = clean(name)?.lowercase()?.replace('ё', 'е') ?: ""

    /** Название: без лишних пробелов, с большой буквы, до [NAME_MAX] знаков; пустое — null. */
    fun clean(name: String): String? {
        val line = name.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ")
        if (line.isEmpty()) return null
        return line.take(NAME_MAX).replaceFirstChar { it.uppercaseChar() }
    }

    fun cleanNote(note: String): String = note.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ").take(NOTE_MAX)

    /**
     * Что ввели в «Добавить…»: «молоко 2» — «Молоко» с уточнением «2», «сыр 300 г» — «Сыр», «300 г». Уточнение —
     * с первого слова, которое начинается с цифры. Пустое название — null.
     */
    fun input(text: String): Pair<String, String>? {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        val at = words.indexOfFirst { it.first().isDigit() }.takeIf { it > 0 } ?: words.size
        val name = clean(words.take(at).joinToString(" ")) ?: return null
        return name to cleanNote(words.drop(at).joinToString(" "))
    }

    /**
     * Добавили «нужно купить»: товар с таким названием уже есть (куплен раньше или уже нужен) — он снова нужен,
     * уточнение — новое, если его написали; иначе — новый товар.
     */
    fun add(existing: ShopItem?, name: String, note: String, me: String, section: String = ShopSections.OTHER): ShopItem =
        existing?.copy(need = true, note = note.ifEmpty { existing.note }, addedBy = me)
            ?: ShopItem(idFor(name), name, section, note, addedBy = me)

    /** Нажали на плитку: нужное — куплено сейчас, купленное — снова нужно (тем, кто нажал). */
    fun toggle(item: ShopItem, me: String, now: Long): ShopItem =
        if (item.need) item.copy(need = false, boughtAt = now, boughtBy = me) else item.copy(need = true, addedBy = me)

    /** «Нужно купить» — по разделам в порядке [order], внутри раздела — по алфавиту; пустых разделов нет. */
    fun groups(items: List<ShopItem>, order: List<ShopSection> = ShopSections.ALL): List<ShopGroup> {
        val needed = items.filter { it.need }.groupBy { it.section }
        return order.mapNotNull { section ->
            needed[section.id]?.let { list -> ShopGroup(section, list.sortedWith(compareBy({ key(it.name) }, { it.id }))) }
        }
    }

    /** «Недавно купленное»: последние [RECENT_MAX], свежие первыми. */
    fun recent(items: List<ShopItem>): List<ShopItem> =
        items.filter { !it.need }.sortedWith(compareByDescending<ShopItem> { it.boughtAt }.thenBy { it.id }).take(RECENT_MAX)

    /** Сколько нужно купить — для чипа списка и значка на вкладке. */
    fun needCount(items: List<ShopItem>): Int = items.count { it.need }
}

/**
 * Название и значок списка: запись `shop_list` в его области, id записи — id списка. [going] — кто и когда нажал
 * «Иду в магазин» (человек → миллисекунды UTC, `ShopTrips`).
 */
data class ShopListMeta(
    val id: String,
    val name: String,
    val icon: String = ShopListIcons.CART,
    val sections: String? = null,
    val going: Map<String, Long> = emptyMap(),
)

object ShopListIcons {
    const val CART = "cart"
    const val HOME = "home"
    const val PHARMACY = "pharmacy"
    const val LEAF = "leaf"
    const val SUITCASE = "suitcase"
    const val GIFT = "gift"
    val ALL = listOf(CART, HOME, PHARMACY, LEAF, SUITCASE, GIFT)
}

object ShopListRecords {
    const val ENTITY = "shop_list"
    const val NAME = "name"
    const val ICON = "icon"
    const val SECTIONS = "sections"
    const val NAME_MAX = 30

    /** Название без записи: «Продукты» у списка по умолчанию, у остальных — «Список». */
    fun parse(id: String, fields: Map<String, String?>?): ShopListMeta = ShopListMeta(
        id = id,
        name = fields?.get(NAME)?.takeIf { it.isNotBlank() } ?: if (id == ShopLists.PRODUCTS) ShopLists.PRODUCTS_NAME else "Список",
        icon = fields?.get(ICON)?.takeIf { it in ShopListIcons.ALL } ?: ShopListIcons.CART,
        sections = fields?.get(SECTIONS)?.takeIf { it.isNotBlank() },
        going = fields.orEmpty().mapNotNull { (field, value) ->
            if (!field.startsWith(ShopTrips.FIELD)) return@mapNotNull null
            value?.toLongOrNull()?.let { field.removePrefix(ShopTrips.FIELD) to it }
        }.toMap(),
    )

    /** Название списка: без лишних пробелов, 1–[NAME_MAX] знаков; пустое — null. */
    fun cleanName(name: String): String? =
        name.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ").take(NAME_MAX).ifEmpty { null }
}
