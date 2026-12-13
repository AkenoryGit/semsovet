package com.akenory.semsovet.ui.menu

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Ingredients
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDays
import com.akenory.semsovet.core.menu.Recipe
import com.akenory.semsovet.core.menu.Recipes
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.menu.WantSort
import com.akenory.semsovet.core.menu.WantStatus
import com.akenory.semsovet.core.menu.Wants
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.family.SheetTitle
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

const val DISH_TEXT_TAG = "menu-dish-text"
const val DISH_SAVE_TAG = "menu-dish-save"
const val DISH_REMOVE_TAG = "menu-dish-remove"
const val PLACE_SAVE_TAG = "menu-place-save"
const val WANT_COOKED_TAG = "menu-want-cooked"
const val WANT_DELETE_TAG = "menu-want-delete"
const val WANT_NAME_TAG = "menu-want-name"
const val RECIPE_NAME_TAG = "menu-recipe-name"
const val RECIPE_LINK_TAG = "menu-recipe-link"
const val RECIPE_INGREDIENTS_TAG = "menu-recipe-ingredients"
const val RECIPE_STEPS_TAG = "menu-recipe-steps"
const val RECIPE_SAVE_TAG = "menu-recipe-save"
const val INGREDIENTS_TO_SHOP_TAG = "menu-ingredients-to-shop"
const val INGREDIENTS_ADD_TAG = "menu-ingredients-add"

fun placeDayTag(date: LocalDate) = "menu-place-day-$date"

fun placeMealTag(meal: Meal) = "menu-place-meal-${meal.id}"

fun dishWantTag(id: String) = "menu-dish-want-$id"

fun ingredientTag(name: String) = "menu-ingredient-$name"

/**
 * Ячейка меню (04-menu п. 4.2): блюдо текстом, из хотелок или из рецептов. Изменённый текст отвязывает хотелку —
 * это уже другое блюдо.
 */
@Composable
internal fun ColumnScope.DishSheet(session: Session, data: MenuData, date: LocalDate, meal: Meal) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val current = data.days.firstOrNull { it.date == date }?.dishes?.get(meal)
    var text by remember { mutableStateOf(current?.text.orEmpty()) }
    var wantId by remember { mutableStateOf(current?.wantId) }
    var recipeId by remember { mutableStateOf(current?.recipeId) }
    SheetTitle(meal.title, Dates.short(date))
    TextInput("Блюдо", text, { text = it.take(Wants.NAME_MAX) }, placeholder = "Плов, сырники, суп", tag = DISH_TEXT_TAG)
    val wants = Wants.active(data.wants, WantSort.PLUS).filter { it.id == wantId || Wants.status(it, data.days, data.today) == WantStatus.Open }
    if (wants.isNotEmpty()) {
        PickRow("Из хотелок") {
            wants.forEach { want ->
                Chip(want.name, want.id == wantId, {
                    text = want.name
                    wantId = want.id
                    recipeId = data.recipes.firstOrNull { it.name.equals(want.name, ignoreCase = true) }?.id
                }, Modifier.testTag(dishWantTag(want.id)))
            }
        }
    }
    if (data.recipes.isNotEmpty()) {
        PickRow("Из рецептов") {
            data.recipes.forEach { recipe ->
                Chip(recipe.name, recipe.id == recipeId, {
                    text = recipe.name
                    recipeId = recipe.id
                })
            }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        MainButton("Готово", onClick = {
            val clean = Wants.cleanLine(text, Wants.NAME_MAX)
            val want = data.want(wantId)?.takeIf { it.name == clean }
            val recipe = data.recipe(recipeId)?.takeIf { it.name == clean || want != null }
            val dish = clean.ifEmpty { null }?.let { Dish(it, want?.id, recipe?.id, by = data.me) }
            scope.launch {
                if (dish != current) session.menu.setDish(date, meal, dish)
                sheets.hide()
            }
        }, modifier = Modifier.fillMaxWidth().testTag(DISH_SAVE_TAG))
        if (current != null) {
            TextAction("Убрать из меню", onClick = {
                scope.launch {
                    session.menu.setDish(date, meal, null)
                    sheets.hide()
                }
            }, modifier = Modifier.testTag(DISH_REMOVE_TAG))
        }
    }
}

/** «В меню» у хотелки: день недели и приём пищи. По умолчанию — ближайший день с пустым ужином. */
@Composable
internal fun ColumnScope.PlaceSheet(session: Session, data: MenuData, want: Want, weekStart: LocalDate) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val dates = MenuDays.week(weekStart).filter { it >= data.today }.ifEmpty { MenuDays.week(MenuDays.weekStart(data.today)).filter { it >= data.today } }
    val meals = Meal.of(data.snack)
    val free = dates.firstOrNull { date -> data.days.firstOrNull { it.date == date }?.dishes?.get(Meal.DINNER) == null } ?: dates.first()
    var date by remember { mutableStateOf(free) }
    var meal by remember { mutableStateOf(Meal.DINNER) }
    SheetTitle(want.name, "Когда готовим?")
    PickRow("День") {
        dates.forEach { d -> Chip(if (d == data.today) "Сегодня" else Dates.short(d), d == date, { date = d }, Modifier.testTag(placeDayTag(d))) }
    }
    PickRow("Приём пищи") {
        meals.forEach { m -> Chip(m.title, m == meal, { meal = m }, Modifier.testTag(placeMealTag(m))) }
    }
    val taken = data.days.firstOrNull { it.date == date }?.dishes?.get(meal)
    if (taken != null) Text("Сейчас там «${taken.text}» — заменим", style = SemsovetTheme.type.bodySmall, color = SemsovetTheme.colors.inkMuted)
    MainButton("Поставить", onClick = {
        val recipe = data.recipes.firstOrNull { it.name.equals(want.name, ignoreCase = true) }
        scope.launch {
            session.menu.setDish(date, meal, Dish(want.name, want.id, recipe?.id, by = data.me))
            sheets.hide()
        }
    }, modifier = Modifier.fillMaxWidth().testTag(PLACE_SAVE_TAG))
}

/** Хотелка подробно: автор правит название, «когда» и ссылку; «Приготовлено» — любой; удалить — автор. */
@Composable
internal fun ColumnScope.WantSheet(session: Session, data: MenuData, want: Want) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val mine = want.author == data.me
    var name by remember { mutableStateOf(want.name) }
    var whenNote by remember { mutableStateOf(want.whenNote) }
    var link by remember { mutableStateOf(want.link) }
    val who = want.wanters.mapNotNull { data.name(it) }.joinToString(", ")
    SheetTitle(want.name, if (who.isNotEmpty()) "Хотят: $who" else null)
    if (mine) {
        TextInput("Название", name, { name = it.take(Wants.NAME_MAX) }, tag = WANT_NAME_TAG)
        TextInput("Когда", whenNote, { whenNote = it.take(Wants.WHEN_MAX) }, placeholder = "На завтрак, на выходных")
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Wants.WHEN_HINTS.forEach { hint -> Chip(hint, whenNote == hint, { whenNote = if (whenNote == hint) "" else hint }) }
        }
        TextInput("Ссылка на рецепт", link, { link = it.take(Wants.LINK_MAX) }, placeholder = "https://…", words = false)
    } else {
        if (want.whenNote.isNotEmpty()) Text(want.whenNote, style = SemsovetTheme.type.bodyLarge, color = SemsovetTheme.colors.ink)
        if (want.link.isNotEmpty()) Text(want.link, style = SemsovetTheme.type.bodySmall, color = SemsovetTheme.colors.inkMuted)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (mine) {
            MainButton("Готово", onClick = {
                val after = want.copy(
                    name = Wants.clean(name) ?: want.name,
                    whenNote = Wants.cleanLine(whenNote, Wants.WHEN_MAX),
                    link = link.trim().take(Wants.LINK_MAX),
                )
                scope.launch {
                    session.menu.saveWant(want, after)
                    sheets.hide()
                }
            }, modifier = Modifier.fillMaxWidth())
        }
        TextAction("Приготовлено", onClick = {
            scope.launch {
                session.menu.saveWant(want, Wants.cook(want, nowOf(data)))
                sheets.hide()
            }
        }, modifier = Modifier.testTag(WANT_COOKED_TAG))
        if (mine) {
            TextAction("Удалить хотелку", onClick = {
                scope.launch {
                    session.menu.deleteWant(want.id)
                    sheets.hide()
                }
            }, modifier = Modifier.testTag(WANT_DELETE_TAG))
        }
    }
}

/** Время «приготовлено» — от часов экрана; для истории хватает порядка. */
private fun nowOf(data: MenuData): Long = data.clock()

/**
 * Рецепт (04-menu п. 4.3): название, ссылка, ингредиенты строками, шаги. По ссылке сервер подтягивает название,
 * если его ещё не написали.
 */
@Composable
internal fun ColumnScope.RecipeSheet(session: Session, data: MenuData, recipe: Recipe?, clock: () -> Long, onSaved: (String) -> Unit) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(recipe?.name.orEmpty()) }
    var link by remember { mutableStateOf(recipe?.link.orEmpty()) }
    var ingredients by remember { mutableStateOf(recipe?.ingredients?.joinToString("\n").orEmpty()) }
    var steps by remember { mutableStateOf(recipe?.steps.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    SheetTitle(if (recipe == null) "Новый рецепт" else "Рецепт")
    TextInput("Ссылка", link, { link = it.take(Wants.LINK_MAX) }, placeholder = "Вставьте ссылку — название подтянется", words = false, tag = RECIPE_LINK_TAG, onDone = {
        if (name.isBlank() && link.isNotBlank()) {
            loading = true
            scope.launch {
                session.gifts.preview(link.trim())?.title?.let { if (name.isBlank()) name = it.take(Recipes.NAME_MAX) }
                loading = false
            }
        }
    })
    TextInput("Название", name, { name = it.take(Recipes.NAME_MAX) }, placeholder = if (loading) "Смотрим ссылку…" else "Печёночный торт", error = error, tag = RECIPE_NAME_TAG)
    MultiInput("Ингредиенты — по строке", ingredients, { ingredients = it }, "Печень говяжья — 500 г\nМолоко — 1 стакан", RECIPE_INGREDIENTS_TAG)
    MultiInput("Как готовить", steps, { steps = it.take(Recipes.STEPS_MAX) }, "Шаги своими словами", RECIPE_STEPS_TAG)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        MainButton("Сохранить", onClick = {
            val after = Recipes.build(recipe, name, link, ingredients, steps, data.me, clock())
            if (after == null) {
                error = "Напишите название"
                return@MainButton
            }
            scope.launch {
                session.menu.saveRecipe(recipe, after)
                sheets.hide()
                onSaved(after.id)
            }
        }, modifier = Modifier.fillMaxWidth().testTag(RECIPE_SAVE_TAG))
        if (recipe != null) {
            TextAction("Удалить рецепт", onClick = {
                scope.launch {
                    session.menu.deleteRecipe(recipe.id)
                    sheets.hide()
                }
            })
        }
    }
}

/**
 * «Ингредиенты в покупки» (04-menu п. 4.3): галочки по строкам; что уже нужно в «Продуктах», не дублируется,
 * «есть дома» — снять галочку.
 */
@Composable
internal fun ColumnScope.IngredientsSheet(session: Session, data: MenuData, recipe: Recipe) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val colors = SemsovetTheme.colors
    val itemsFlow = remember { session.shop.items(ShopLists.PRODUCTS) }
    val items by itemsFlow.collectAsState(emptyList())
    val plan = Ingredients.plan(recipe, items)
    val off = remember { mutableStateMapOf<String, Boolean>() }
    val chosen = plan.filter { !it.inList && off[it.itemId] != true }
    SheetTitle("В «Продукты»", recipe.name)
    Column(Modifier.fillMaxWidth().clip(Corners.card), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        plan.forEach { line ->
            val checked = !line.inList && off[line.itemId] != true
            Row(
                Modifier.fillMaxWidth().background(colors.sunken).heightIn(min = 56.dp).testTag(ingredientTag(line.ingredient.name))
                    .clickable(enabled = !line.inList, role = Role.Checkbox) { off[line.itemId] = checked }
                    .padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                CheckMark(checked)
                Column(Modifier.weight(1f)) {
                    Text(line.ingredient.name, style = SemsovetTheme.type.bodyLarge, color = if (line.inList) colors.inkMuted else colors.ink)
                    val sub = if (line.inList) "уже в списке" else line.ingredient.note
                    if (sub.isNotEmpty()) Text(sub, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                }
            }
        }
    }
    MainButton(
        if (chosen.isEmpty()) "Всё уже есть" else "Добавить ${chosen.size} в «Продукты»",
        onClick = {
            val edits = Ingredients.toShop(chosen.map { it.ingredient }, items, data.me)
            scope.launch {
                edits.forEach { (before, after) -> session.shop.save(ShopLists.PRODUCTS, before, after) }
                sheets.hide()
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(INGREDIENTS_ADD_TAG),
    )
}

@Composable
private fun CheckMark(on: Boolean) {
    val colors = SemsovetTheme.colors
    Box(
        Modifier.size(Sizes.checkbox).clip(Corners.checkbox).background(if (on) colors.kumach else colors.tile)
            .border(if (on) 0.dp else 1.5.dp, colors.outline, Corners.checkbox),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Check, contentDescription = null, tint = colors.onKumach, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun PickRow(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(title, style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = SemsovetTheme.colors.inkMuted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) { content() }
    }
}

/** Поле в несколько строк: ингредиенты и шаги рецепта. */
@Composable
private fun MultiInput(label: String, value: String, onChange: (String) -> Unit, placeholder: String, tag: String) {
    val colors = SemsovetTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            modifier = Modifier.fillMaxWidth().testTag(tag),
            textStyle = SemsovetTheme.type.bodyLarge.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.kumach),
            minLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(Corners.field).background(colors.tile)
                        .border(1.5.dp, colors.outline, Corners.field).padding(Spacing.l),
                ) {
                    if (value.isEmpty()) Text(placeholder, style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted)
                    inner()
                }
            },
        )
    }
}
