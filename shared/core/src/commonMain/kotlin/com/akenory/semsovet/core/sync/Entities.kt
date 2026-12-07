package com.akenory.semsovet.core.sync

/**
 * Виды записей и область, в которой каждый живёт. Сервер не принимает запись в чужой области:
 * голос, по ошибке записанный в `wish:anya`, ушёл бы Ане — поэтому вид записи жёстко привязан к виду области.
 * Список дополняют шаги, которые вводят новые записи.
 */
object Entities {
    private val kinds: Map<String, ScopeKind> = mapOf(
        // Семья (шаги 1.8, 1.10)
        "family" to ScopeKind.FAMILY,
        "person" to ScopeKind.FAMILY,
        "profile" to ScopeKind.FAMILY,
        "important_date" to ScopeKind.FAMILY,
        // Подарки (этап 2): желание видят все, остальное — все, кроме того, кому дарят
        "wish" to ScopeKind.WISH,
        "vote" to ScopeKind.GIFT,
        "booking" to ScopeKind.GIFT,
        "pool_share" to ScopeKind.GIFT,
        "gift_comment" to ScopeKind.GIFT,
        "purchase" to ScopeKind.GIFT,
        "gift_idea" to ScopeKind.GIFT,
        "occasion_budget" to ScopeKind.GIFT,
        // Покупки (этап 3)
        "shop_list" to ScopeKind.SHOP,
        "shop_item" to ScopeKind.SHOP,
        // Меню (этап 4)
        "want" to ScopeKind.MENU,
        "menu_day" to ScopeKind.MENU,
        "recipe" to ScopeKind.MENU,
        // Сейф (этап 5): запись — одним полем payload, чтобы шифрование можно было добавить потом
        "vault_entry" to ScopeKind.VAULT,
    )

    val all: Set<String> get() = kinds.keys

    fun scopeKindOf(entity: String): ScopeKind? = kinds[entity]
}
