package com.akenory.semsovet.core.shop

import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.FamilyAccess
import com.akenory.semsovet.core.sync.Scope

/**
 * Списки покупок (03-shopping п. 3.1): кто какой список видит. Это решает сервер — от этого зависит, на какие
 * телефоны уходит область `shop:<список>`, — поэтому состав списка хранится в его таблице и меняется только через
 * `/family/shop-lists`. Название и значок списка — обычная запись `shop_list` в самой области: их возит обмен.
 */
object ShopLists {
    /** «Продукты» есть в каждой семье сразу, удалить их нельзя. */
    const val PRODUCTS = "products"
    const val PRODUCTS_NAME = "Продукты"

    /** Своих списков в семье — не больше, чем помещается чипами без долгой прокрутки. */
    const val MAX_LISTS = 20

    /**
     * Кто видит список: [chosen] = null — вся семья без родственников, и те, кто придёт потом, тоже. Выбранные
     * вручную — только те, кто сейчас в семье и не родственник: вышедший и родственник покупок не видят.
     */
    fun members(people: List<Person>, chosen: Set<String>?): Set<String> {
        if (chosen == null) return FamilyAccess.defaultShopMembers(people)
        val allowed = FamilyAccess.defaultShopMembers(people)
        return chosen.filterTo(mutableSetOf()) { it in allowed }
    }

    /** Почему [actor] не может завести список; null — может. Покупки — для всех, кроме родственников. */
    fun create(actor: Person, existing: Int): String? = when {
        actor.left || actor.role == Role.RELATIVE -> NOT_FOR_RELATIVES
        existing >= MAX_LISTS -> "В семье уже $MAX_LISTS списков — удалите ненужный"
        else -> null
    }

    /**
     * Почему [actor] не может поставить списку состав [chosen] (null — вся семья без родственников); null — может.
     * Менять состав может тот, кто видит список, и себя он из списка не убирает — иначе потеряет его.
     */
    fun changeMembers(actor: Person, people: List<Person>, current: Set<String>, chosen: Set<String>?): String? = when {
        actor.role == Role.RELATIVE || actor.id !in current -> NOT_YOURS
        chosen == null -> null
        chosen.any { id -> people.none { it.id == id && !it.left } } -> "Этого человека нет в семье"
        chosen.any { id -> people.first { it.id == id }.role == Role.RELATIVE } -> "Родственникам видны только подарки"
        actor.id !in chosen -> "Себя из списка не убрать — иначе он у вас пропадёт"
        else -> null
    }

    /** Почему [actor] не может удалить список [id]; null — может. */
    fun delete(actor: Person, id: String, current: Set<String>): String? = when {
        id == PRODUCTS -> "«Продукты» удалить нельзя — их можно переименовать"
        actor.role == Role.RELATIVE || actor.id !in current -> NOT_YOURS
        else -> null
    }

    /** Идентификатор нового списка придумывает телефон: так он сразу пишет название в область списка. */
    fun isValidId(id: String): Boolean = Scope.isValidId(id)

    private const val NOT_FOR_RELATIVES = "Родственникам видны только подарки"
    private const val NOT_YOURS = "Этот список вам не виден"
}
