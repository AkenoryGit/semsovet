package com.akenory.semsovet.data.menu

import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.MenuDays
import com.akenory.semsovet.core.menu.Recipe
import com.akenory.semsovet.core.menu.Recipes
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.menu.Wants
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.account.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/**
 * Меню и хотелки на этом телефоне (этап 4): хотелки — записи `want`, дни меню — `menu_day` (id — дата), рецепты —
 * `recipe`, все в области `menu` (её видят все, кроме родственников). Правки ложатся в базу сразу и уходят обменом.
 */
class MenuRepo internal constructor(private val session: Session) {
    fun wants(): Flow<List<Want>> =
        flow { emitAll(session.store().observe(Scope.Menu, Wants.ENTITY)) }
            .map { records -> records.map { Wants.parse(it.id, it.fields) }.filter { it.name.isNotEmpty() } }
            .catch { emit(emptyList()) }

    fun days(): Flow<List<MenuDay>> =
        flow { emitAll(session.store().observe(Scope.Menu, MenuDays.ENTITY)) }
            .map { records -> records.mapNotNull { MenuDays.parse(it.id, it.fields) }.sortedBy { it.date } }
            .catch { emit(emptyList()) }

    fun recipes(): Flow<List<Recipe>> =
        flow { emitAll(session.store().observe(Scope.Menu, Recipes.ENTITY)) }
            .map { records -> Recipes.sorted(records.map { Recipes.parse(it.id, it.fields) }) }
            .catch { emit(emptyList()) }

    suspend fun saveWant(before: Want?, after: Want) {
        val changes = Wants.changes(before, after).let { if (before == null) it + (Change.DELETED to null) else it }
        if (changes.isNotEmpty()) session.store().edit(Scope.Menu, Wants.ENTITY, after.id, changes)
    }

    suspend fun deleteWant(id: String) = session.store().delete(Scope.Menu, Wants.ENTITY, id)

    /** Поставить блюдо в ячейку дня (null — убрать). */
    suspend fun setDish(date: LocalDate, meal: Meal, dish: Dish?) =
        session.store().edit(Scope.Menu, MenuDays.ENTITY, MenuDays.id(date), MenuDays.cell(meal, dish))

    /** Правки нескольких дней сразу: «Повторить прошлую неделю», «Очистить неделю». */
    suspend fun editDays(edits: Map<LocalDate, Map<String, String?>>) {
        edits.forEach { (date, fields) -> if (fields.isNotEmpty()) session.store().edit(Scope.Menu, MenuDays.ENTITY, MenuDays.id(date), fields) }
    }

    suspend fun saveRecipe(before: Recipe?, after: Recipe) {
        val changes = Recipes.changes(before, after).let { if (before == null) it + (Change.DELETED to null) else it }
        if (changes.isNotEmpty()) session.store().edit(Scope.Menu, Recipes.ENTITY, after.id, changes)
    }

    suspend fun deleteRecipe(id: String) = session.store().delete(Scope.Menu, Recipes.ENTITY, id)
}
