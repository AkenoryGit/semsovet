package com.akenory.semsovet.core.shop

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Товар в виджете «Продукты»: id — чтобы отметить, название — на плитке. */
@Serializable
data class WidgetItem(val id: String, val name: String)

/**
 * Что показывает виджет «Продукты» (03-shopping п. 3.5, шаги 3.4 и 3.4а): название списка и нужное по разделам магазина.
 * На iPhone приложение пишет его в общую папку группы приложений (`widget/products.json`), виджет на Swift читает;
 * [signedIn] = false — «Войдите в Семсовет».
 */
@Serializable
data class WidgetSnapshot(val title: String, val items: List<WidgetItem>, val signedIn: Boolean = true)

object ShopWidgetData {
    /** Больше плиток не влезет даже в большой виджет iPhone (4 ряда по 3); остальное — «и ещё N» по [WidgetSnapshot.items]. */
    const val SHOWN_MAX = 12

    private val json = Json { ignoreUnknownKeys = true }

    /** Нужное в порядке экрана: разделы — как у списка ([sections] — сохранённый порядок), внутри — по алфавиту. */
    fun need(items: List<ShopItem>, sections: String?): List<ShopItem> =
        ShopItems.groups(items, ShopSections.order(sections)).flatMap { it.items }

    fun snapshot(meta: ShopListMeta?, items: List<ShopItem>): WidgetSnapshot =
        WidgetSnapshot(meta?.name ?: ShopLists.PRODUCTS_NAME, need(items, meta?.sections).map { WidgetItem(it.id, it.name) })

    val signedOut = WidgetSnapshot(ShopLists.PRODUCTS_NAME, emptyList(), signedIn = false)

    fun encode(snapshot: WidgetSnapshot): String = json.encodeToString(WidgetSnapshot.serializer(), snapshot)

    fun decode(text: String): WidgetSnapshot? = runCatching { json.decodeFromString(WidgetSnapshot.serializer(), text) }.getOrNull()

    /**
     * Отметки из виджета iPhone (с iOS 17 — нажатие по плитке): виджет дописывает id строкой в общий файл, приложение
     * при открытии отмечает «куплено» только то, что всё ещё нужно, — повтор и уже купленное пропускаются.
     */
    fun bought(lines: String, items: List<ShopItem>): List<ShopItem> {
        val ids = lines.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return items.filter { it.need && it.id in ids }
    }
}
