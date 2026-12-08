package com.akenory.semsovet.core.shop

/**
 * «Иду в магазин» (03-shopping п. 3.4): нажатие пишет в запись списка поле `going_<человек>` со временем. Кнопка у
 * нажавшего прячется на час — так семья получает «Паша идёт в магазин» не чаще раза в час; остальные этот час видят
 * плашку «Паша в магазине — добавьте, что нужно». Пуш семье — вместе с пушами (шаг 1.9б).
 */
object ShopTrips {
    const val FIELD = "going_"
    const val HOUR_MS = 60 * 60 * 1000L

    fun field(personId: String) = FIELD + personId

    /** Можно нажать «Иду в магазин»: сам не нажимал последний час. */
    fun canGo(meta: ShopListMeta, me: String, now: Long): Boolean = meta.going[me]?.let { now - it !in 0 until HOUR_MS } ?: true

    /** Кто из остальных сейчас в магазине — нажал меньше часа назад; первым — кто нажал позже. */
    fun shoppers(meta: ShopListMeta, me: String, now: Long): List<String> =
        meta.going.filter { (who, at) -> who != me && now - at in 0 until HOUR_MS }.entries.sortedByDescending { it.value }.map { it.key }
}

/**
 * Живая полоска (03-shopping п. 3.4, макет 0.6): список изменил другой, пока он открыт, — короткая тёмная полоска
 * снизу: «Аня · добавлено: сметана, 15 %», «Аня · куплено: молоко, хлеб». Пол человека приложение не знает, поэтому
 * без «добавила».
 */
object ShopLive {
    private const val SHOWN = 3

    /** Что сказать полоской после перехода [before] → [after]; своё ([me]) и неизвестных людей не показываем. */
    fun note(before: List<ShopItem>, after: List<ShopItem>, me: String, name: (String) -> String?): String? {
        val old = before.associateBy { it.id }
        val added = after.filter { it.need && old[it.id]?.need != true && it.addedBy != null && it.addedBy != me }
        val bought = after.filter { !it.need && old[it.id]?.need == true && it.boughtBy != null && it.boughtBy != me }
        val (who, verb, items) = when {
            added.isNotEmpty() -> Triple(added.first().addedBy!!, "добавлено", added.filter { it.addedBy == added.first().addedBy })
            bought.isNotEmpty() -> Triple(bought.first().boughtBy!!, "куплено", bought.filter { it.boughtBy == bought.first().boughtBy })
            else -> return null
        }
        val person = name(who) ?: return null
        val what = items.take(SHOWN).joinToString(", ") { item -> listOf(lower(item.name), item.note).filter { it.isNotEmpty() }.joinToString(", ") }
        val more = items.size - SHOWN
        return "$person · $verb: $what" + if (more > 0) " и ещё $more" else ""
    }

    /** «Сметана» → «сметана», но «Coca-Cola» и «ЗОЖ» — как есть. */
    private fun lower(name: String): String =
        if (name.length > 1 && name[0].isUpperCase() && name.drop(1).none { it.isUpperCase() }) name.replaceFirstChar { it.lowercase() } else name
}
