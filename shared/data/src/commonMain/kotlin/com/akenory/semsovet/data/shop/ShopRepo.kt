package com.akenory.semsovet.data.shop

import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopListMeta
import com.akenory.semsovet.core.shop.ShopListRecords
import com.akenory.semsovet.core.shop.ShopTrips
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.account.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Покупки на этом телефоне (этап 3). Товары — записи `shop_item` в области `shop:<список>`, название и значок
 * списка — запись `shop_list` там же. Правки ложатся в базу сразу и уходят обменом; без связи всё работает так же
 * (03-shopping п. 3.4). Какие списки человеку видны и кто их видит — `FamilyInfo.shopLists`, меняет `FamilyRepo`.
 */
class ShopRepo internal constructor(private val session: Session) {
    /** Товары списка [listId]; база стёрта — пусто. */
    fun items(listId: String): Flow<List<ShopItem>> =
        flow { emitAll(session.store().observe(Scope.shop(listId), ShopItems.ENTITY)) }
            .map { records -> records.map { ShopItems.parse(it.id, it.fields) }.filter { it.name.isNotEmpty() } }
            .catch { emit(emptyList()) }

    /** Товары нескольких списков — для чисел на чипах: список → товары. */
    fun itemsOf(listIds: List<String>): Flow<Map<String, List<ShopItem>>> =
        if (listIds.isEmpty()) flowOf(emptyMap()) else combine(listIds.map { id -> items(id).map { id to it } }) { it.toMap() }

    /** Названия и значки списков [listIds]; у списка без записи — «Продукты» или «Список». */
    fun lists(listIds: List<String>): Flow<Map<String, ShopListMeta>> =
        if (listIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(listIds.map { id -> meta(id).map { id to it } }) { it.toMap() }
        }

    private fun meta(listId: String): Flow<ShopListMeta> =
        flow { emitAll(session.store().observe(Scope.shop(listId), ShopListRecords.ENTITY)) }
            .map { records -> ShopListRecords.parse(listId, records.firstOrNull { it.id == listId }?.fields) }
            .catch { emit(ShopListRecords.parse(listId, null)) }

    /**
     * Добавить или изменить товар: уходят только изменённые поля. Id товара — от названия, поэтому новый товар может
     * совпасть с удалённым раньше: у такого снимается пометка «удалён», иначе он так и остался бы скрыт.
     */
    suspend fun save(listId: String, before: ShopItem?, after: ShopItem) {
        val changes = ShopItems.changes(before, after).let { if (before == null) it + (Change.DELETED to null) else it }
        if (changes.isNotEmpty()) session.store().edit(Scope.shop(listId), ShopItems.ENTITY, after.id, changes)
    }

    suspend fun delete(listId: String, id: String) = session.store().delete(Scope.shop(listId), ShopItems.ENTITY, id)

    /** «Иду в магазин» (03-shopping п. 3.4): время нажатия [personId] — в запись списка, у всех, кто его видит. */
    suspend fun goShopping(listId: String, personId: String, now: Long) =
        session.store().edit(Scope.shop(listId), ShopListRecords.ENTITY, listId, mapOf(ShopTrips.field(personId) to now.toString()))

    /** Название, значок и порядок разделов списка; null — не менять. */
    suspend fun describe(listId: String, name: String? = null, icon: String? = null, sections: String? = null) {
        val fields = buildMap {
            name?.let { put(ShopListRecords.NAME, it) }
            icon?.let { put(ShopListRecords.ICON, it) }
            sections?.let { put(ShopListRecords.SECTIONS, it) }
        }
        if (fields.isNotEmpty()) session.store().edit(Scope.shop(listId), ShopListRecords.ENTITY, listId, fields)
    }
}
