package com.akenory.semsovet.core.menu

import com.akenory.semsovet.core.shop.ShopCatalog
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopSections
import com.akenory.semsovet.core.sync.Ids

/**
 * Рецепт (04-menu п. 4.3) — запись `recipe` в области `menu`: название, ссылка, ингредиенты строками
 * («Печень говяжья — 500 г»), шаги текстом. Название и картинку по ссылке подтягивает сервер (`/link-preview`).
 */
data class Recipe(
    val id: String,
    val name: String,
    val link: String = "",
    val ingredients: List<String> = emptyList(),
    val steps: String = "",
    val author: String? = null,
    val createdAt: Long = 0,
)

object Recipes {
    const val ENTITY = "recipe"
    const val NAME = "name"
    const val LINK = "link"
    const val INGREDIENTS = "ingredients"
    const val STEPS = "steps"
    const val AUTHOR = "author"
    const val CREATED_AT = "created_at"

    const val NAME_MAX = 80
    const val LINE_MAX = 80
    const val LINES_MAX = 60
    const val STEPS_MAX = 8000

    fun parse(id: String, fields: Map<String, String?>): Recipe = Recipe(
        id = id,
        name = fields[NAME].orEmpty(),
        link = fields[LINK].orEmpty(),
        ingredients = fields[INGREDIENTS].orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() },
        steps = fields[STEPS].orEmpty(),
        author = fields[AUTHOR]?.takeIf { it.isNotBlank() },
        createdAt = fields[CREATED_AT]?.toLongOrNull() ?: 0,
    )

    fun fields(recipe: Recipe): Map<String, String?> = mapOf(
        NAME to recipe.name,
        LINK to recipe.link.ifEmpty { null },
        INGREDIENTS to recipe.ingredients.joinToString("\n").ifEmpty { null },
        STEPS to recipe.steps.ifEmpty { null },
        AUTHOR to recipe.author,
        CREATED_AT to recipe.createdAt.takeIf { it > 0 }?.toString(),
    )

    fun changes(before: Recipe?, after: Recipe): Map<String, String?> {
        val now = fields(after)
        if (before == null) return now.filterValues { it != null }
        val was = fields(before)
        return now.filter { (field, value) -> was[field] != value }
    }

    /**
     * Рецепт из полей шторки: ингредиенты — по строке, пустые строки выкидываются. Пустое название — null
     * (у рецепта по ссылке название подставит превью до сохранения).
     */
    fun build(
        before: Recipe?,
        name: String,
        link: String,
        ingredients: String,
        steps: String,
        me: String,
        now: Long,
        id: String = before?.id ?: Ids.newId(),
    ): Recipe? {
        val clean = Wants.cleanLine(name, NAME_MAX).ifEmpty { null }?.replaceFirstChar { it.uppercaseChar() } ?: return null
        val lines = ingredients.lines().map { Wants.cleanLine(it, LINE_MAX) }.filter { it.isNotEmpty() }.take(LINES_MAX)
        return Recipe(
            id = id,
            name = clean,
            link = link.trim().take(Wants.LINK_MAX),
            ingredients = lines,
            steps = steps.trim().take(STEPS_MAX),
            author = before?.author ?: me,
            createdAt = before?.createdAt?.takeIf { it > 0 } ?: now,
        )
    }

    /** По алфавиту, без пустых. */
    fun sorted(recipes: List<Recipe>): List<Recipe> =
        recipes.filter { it.name.isNotEmpty() }.sortedWith(compareBy({ it.name.lowercase().replace('ё', 'е') }, { it.id }))
}

/** Строка ингредиента для покупок: название товара и уточнение («500 г»). */
data class Ingredient(val name: String, val note: String)

/**
 * Что из рецепта положить в покупки (04-menu п. 4.3). [inList] — товар уже нужен в списке: галочка снята, дубля не
 * будет. [checked] — по умолчанию в покупки идёт всё, чего в списке ещё нет; «есть дома» снимается галочкой.
 */
data class IngredientToBuy(val ingredient: Ingredient, val itemId: String, val inList: Boolean) {
    val checked: Boolean get() = !inList
}

object Ingredients {
    private val SEPARATORS = listOf(" — ", " – ", " - ", ": ", " —", "— ", "\t")

    /**
     * «Печень говяжья — 500 г» → «Печень говяжья», «500 г»; «Соль» → «Соль»; «молоко 2 стакана» → «Молоко»,
     * «2 стакана» (как поле «Добавить…» в покупках). Пустая строка — null.
     */
    fun parse(line: String): Ingredient? {
        val text = line.trim().trimStart('-', '•', '*', '·').trim()
        if (text.isEmpty()) return null
        SEPARATORS.forEach { sep ->
            val at = text.indexOf(sep)
            if (at > 0) {
                val name = ShopItems.clean(text.substring(0, at)) ?: return@forEach
                return Ingredient(name, ShopItems.cleanNote(text.substring(at + sep.length)))
            }
        }
        val (name, note) = ShopItems.input(text) ?: return null
        return Ingredient(name, note)
    }

    /** Ингредиенты рецепта для шторки «В покупки»: без повторов, с отметкой «уже в списке». */
    fun plan(recipe: Recipe, listItems: List<ShopItem>): List<IngredientToBuy> {
        val needed = listItems.filter { it.need }.map { it.id }.toSet()
        return recipe.ingredients.mapNotNull(::parse).distinctBy { ShopItems.idFor(it.name) }.map {
            val id = ShopItems.idFor(it.name)
            IngredientToBuy(it, id, id in needed)
        }
    }

    /**
     * Правки покупок для отмеченных [chosen]: товар уже есть (куплен раньше) — снова нужен, иначе новый, с разделом
     * из каталога или истории. Уже нужные товары не трогаются — так в «Продуктах» нет дублей. Пара — «было · стало».
     */
    fun toShop(chosen: List<Ingredient>, listItems: List<ShopItem>, me: String, history: List<ShopItem> = listItems): List<Pair<ShopItem?, ShopItem>> {
        val byId = listItems.associateBy { it.id }
        return chosen.distinctBy { ShopItems.idFor(it.name) }.mapNotNull { ing ->
            val existing = byId[ShopItems.idFor(ing.name)]
            if (existing?.need == true) return@mapNotNull null
            val section = existing?.section ?: ShopCatalog.sectionFor(ing.name, history) ?: ShopSections.OTHER
            existing to ShopItems.add(existing, ing.name, ing.note, me, section)
        }
    }
}
