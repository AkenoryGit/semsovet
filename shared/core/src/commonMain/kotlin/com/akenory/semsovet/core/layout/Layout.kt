package com.akenory.semsovet.core.layout

import com.akenory.semsovet.core.family.Role

/**
 * Раскладка экрана по ширине окна (ТЗ 06-home, п. 6.3).
 *
 * Fold 8 сложенный — около 476 dp в ширину, разложенный — около 932 dp, iPhone — 390–440 dp.
 * С [WIDE_FROM_DP] экран широкий: вкладки столбиком слева, две панели — список и карточка.
 */
object Layout {
    /** Вкладки по роли (01-family п. 1.3, шаг 2.9): родственнику — только «Подарки» и «Ещё». Первая — «домашняя». */
    fun tabs(role: Role?): List<Tab> = if (role == Role.RELATIVE) listOf(Tab.GIFTS, Tab.MORE) else Tab.entries - Tab.GARAGE

    const val WIDE_FROM_DP: Int = 600

    /** Столбик вкладок слева на широком экране — как в макетах шагов 0.4–0.5. */
    const val RAIL_DP: Int = 88

    /** Левая панель (список) на широком экране — как в макетах шага 0.5. */
    const val LIST_PANE_DP: Int = 400

    fun isWide(widthDp: Float): Boolean = widthDp >= WIDE_FROM_DP

    /**
     * Ширина левой панели, когда справа от вкладок [contentDp] места: 400 dp, но не больше половины —
     * чтобы в узком «широком» окне (Fold в режиме двух приложений) карточке справа хватало места.
     */
    fun listPaneDp(contentDp: Float): Float = minOf(LIST_PANE_DP.toFloat(), contentDp / 2f)
}

/**
 * Вкладки приложения в порядке по умолчанию (ТЗ 06-home, п. 6.2).
 * Скрывать и переставлять их можно будет в настройках — тогда порядок придёт отсюда же.
 */
enum class Tab(val title: String) {
    HOME("Главная"),
    SHOP("Покупки"),
    GIFTS("Подарки"),
    MENU("Меню"),
    GARAGE("Гараж"),
    MORE("Ещё"),
    ;

    companion object {
        /** Вкладка по сохранённому имени; незнакомое имя (вкладку переименовали или убрали) — «Главная». */
        fun fromSaved(name: String?): Tab = entries.firstOrNull { it.name == name } ?: HOME
    }
}
