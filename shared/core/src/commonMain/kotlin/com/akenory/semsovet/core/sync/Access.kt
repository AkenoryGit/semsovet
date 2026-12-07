package com.akenory.semsovet.core.sync

import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role

/**
 * Права семьи, по которым сервер решает, какие области кому видны и кто может в них писать
 * (architecture.md п. 3.2, 01-family п. 1.3). На сервере это свои таблицы; меняются они только
 * через `/family/...` и `/vault/...`, где сервер проверяет, кто просит.
 *
 * Главное правило — тайна подарков: область `gift:<человек>` никогда не видна самому человеку.
 */
data class FamilyAccess(
    val people: List<Person>,
    /** Список покупок → кто в нём участвует (по умолчанию — все, кроме родственников: [defaultShopMembers]). */
    val shopLists: Map<String, Set<String>> = emptyMap(),
    /** Папка сейфа → кому владелец дал доступ (владелец — тоже в списке). */
    val vaultFolders: Map<String, Set<String>> = emptyMap(),
) {
    private val byId: Map<String, Person> = people.associateBy { it.id }

    fun person(id: String): Person? = byId[id]

    /**
     * Видна ли область [scope] человеку [viewerId] — уходят ли её записи на его телефоны. Вышедший из семьи
     * не видит ничего, а его желания остаются видны семье (01-family п. 1.6).
     */
    fun canSee(viewerId: String, scope: Scope): Boolean {
        val viewer = byId[viewerId]?.takeUnless { it.left } ?: return false
        return when (scope.kind) {
            ScopeKind.FAMILY -> true
            ScopeKind.WISH -> scope.target in byId
            ScopeKind.GIFT -> scope.target in byId && scope.target != viewer.id
            ScopeKind.SHOP -> viewer.role != Role.RELATIVE && viewer.id in shopLists[scope.target].orEmpty()
            ScopeKind.MENU -> viewer.role != Role.RELATIVE
            ScopeKind.VAULT -> viewer.role != Role.RELATIVE && viewer.id in vaultFolders[scope.target].orEmpty()
        }
    }

    /**
     * Может ли человек [writerId] писать в область [scope]. Писать можно только туда, что видно; список желаний
     * правит сам человек, а список ребёнка и профиля без телефона — ещё и взрослые (02-gifts п. 2.1–2.2).
     * Список вышедшего никто не правит: он остаётся семье как был.
     */
    fun canWrite(writerId: String, scope: Scope): Boolean {
        if (!canSee(writerId, scope)) return false
        if (scope.kind != ScopeKind.WISH) return true
        val writer = byId.getValue(writerId)
        val owner = byId.getValue(scope.target!!)
        if (owner.left) return false
        return writer.id == owner.id || writer.role == Role.ADULT && (owner.role == Role.CHILD || !owner.hasApp)
    }

    /** Все области семьи, которые видны человеку: их телефон должен держать целиком. */
    fun visibleScopes(viewerId: String): Set<Scope> {
        if (byId[viewerId]?.left != false) return emptySet()
        val all = buildList {
            add(Scope.Family)
            add(Scope.Menu)
            people.forEach { add(Scope.wish(it.id)); add(Scope.gift(it.id)) }
            shopLists.keys.forEach { add(Scope.shop(it)) }
            vaultFolders.keys.forEach { add(Scope.vault(it)) }
        }
        return all.filterTo(mutableSetOf()) { canSee(viewerId, it) }
    }

    companion object {
        /** Участники нового списка покупок по умолчанию: все, кроме родственников (architecture.md п. 3.2). */
        fun defaultShopMembers(people: List<Person>): Set<String> =
            people.filter { it.role != Role.RELATIVE && !it.left }.mapTo(mutableSetOf()) { it.id }
    }
}
