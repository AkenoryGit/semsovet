package com.akenory.semsovet.ui.menu

import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.MenuDays
import com.akenory.semsovet.core.menu.Recipe
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.menu.WantSort
import com.akenory.semsovet.core.menu.WantStatus
import com.akenory.semsovet.core.menu.Wants
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Avatar
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.ConfirmSheet
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.plus

const val MENU_WEEK_TAG = "menu-week"
const val MENU_WANTS_TAG = "menu-wants"
const val MENU_RECIPES_TAG = "menu-recipes"
const val MENU_WANT_ADD_TAG = "menu-want-add"
const val MENU_REPEAT_TAG = "menu-repeat"
const val MENU_CLEAR_TAG = "menu-clear"
const val MENU_PREV_TAG = "menu-prev"
const val MENU_NEXT_TAG = "menu-next"
const val MENU_NEW_RECIPE_TAG = "menu-new-recipe"
const val MENU_HISTORY_TAG = "menu-history"

fun menuDayTag(date: LocalDate) = "menu-day-$date"

fun menuCellTag(date: LocalDate, meal: Meal) = "menu-cell-$date-${meal.id}"

fun wantTag(id: String) = "menu-want-$id"

fun wantPlusTag(id: String) = "menu-want-plus-$id"

fun wantPlaceTag(id: String) = "menu-want-place-$id"

fun recipeTag(id: String) = "menu-recipe-$id"

/**
 * Что открыто в «Меню» — строкой над веткой по ширине: «» — неделя, «wants» — хотелки, «recipes» — рецепты,
 * «recipe/<id>» — рецепт. Неделя — смещением от текущей, в [MenuTab] отдельно.
 */
object MenuRoutes {
    const val WEEK = ""
    const val WANTS = "wants"
    const val RECIPES = "recipes"
    private const val RECIPE = "recipe/"

    fun recipe(id: String) = RECIPE + id

    fun recipeId(route: String): String? = route.takeIf { it.startsWith(RECIPE) }?.removePrefix(RECIPE)

    fun section(route: String): String = if (recipeId(route) != null) RECIPES else route

    /** Открыт рецепт: системная «Назад» — к рецептам. */
    fun isOpen(route: String) = recipeId(route) != null

    fun up(route: String): String = if (isOpen(route)) RECIPES else WEEK
}

/** Всё, что нужно экранам меню: данные и кто есть кто. */
internal class MenuData(
    val me: String,
    val members: List<MemberInfo>,
    val wants: List<Want>,
    val days: List<MenuDay>,
    val recipes: List<Recipe>,
    val today: LocalDate,
    val snack: Boolean,
    val clock: () -> Long = { 0L },
) {
    fun name(id: String?): String? = members.firstOrNull { it.id == id }?.name

    fun index(id: String?): Int = members.indexOfFirst { it.id == id }.coerceAtLeast(0)

    fun want(id: String?): Want? = wants.firstOrNull { it.id == id }

    fun recipe(id: String?): Recipe? = recipes.firstOrNull { it.id == id }
}

/**
 * Вкладка «Меню» (04-menu): неделя, хотелки и рецепты. На узком экране — дни списком, сегодняшний раскрыт, хотелки
 * полосой сверху; на разложенном Fold — вся неделя сеткой и хотелки колонкой справа (п. 4.2). Хотелку ставят в меню
 * нажатием: полоса → «Поставить» → день и приём пищи.
 */
@Composable
fun MenuTab(session: Session, account: Account, route: String, onRoute: (String) -> Unit, clock: () -> Long, zone: TimeZone) {
    val familyState by session.family.state.collectAsState()
    val members = familyState?.family?.members.orEmpty().filter { !it.left }
    val familyKey = account.personId to familyState?.family?.id
    val wantsFlow = remember(familyKey) { session.menu.wants() }
    val daysFlow = remember(familyKey) { session.menu.days() }
    val recipesFlow = remember(familyKey) { session.menu.recipes() }
    val wants by wantsFlow.collectAsState(emptyList())
    val days by daysFlow.collectAsState(emptyList())
    val recipes by recipesFlow.collectAsState(emptyList())
    val snack by session.menuSnack.collectAsState()
    val today = Dates.day(clock(), zone)
    val data = MenuData(account.personId, members, wants, days, recipes, today, snack, clock)
    var weekShift by rememberSaveable { mutableStateOf(0) }
    val weekStart = MenuDays.weekStart(today).plus(DatePeriod(days = 7 * weekShift))
    val wide = LocalWide.current
    val section = MenuRoutes.section(route)
    val weekScroll = rememberScrollState()
    val wantsScroll = rememberScrollState()
    val recipesScroll = rememberScrollState()

    Column(Modifier.fillMaxSize()) {
        TopBar("Меню")
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.screen),
            horizontalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            Chip("Неделя", section == MenuRoutes.WEEK, { onRoute(MenuRoutes.WEEK) }, Modifier.testTag(MENU_WEEK_TAG))
            // На разложенном Fold хотелки и так справа от недели.
            if (!wide) {
                val n = Wants.active(wants, WantSort.FRESH).size
                Chip(if (n > 0) "Хотелки · $n" else "Хотелки", section == MenuRoutes.WANTS, { onRoute(MenuRoutes.WANTS) }, Modifier.testTag(MENU_WANTS_TAG))
            }
            Chip("Рецепты", section == MenuRoutes.RECIPES, { onRoute(MenuRoutes.RECIPES) }, Modifier.testTag(MENU_RECIPES_TAG))
        }
        Spacer(Modifier.height(Spacing.s))
        val recipeId = MenuRoutes.recipeId(route)
        when {
            recipeId != null -> {
                val recipe = data.recipe(recipeId)
                if (recipe == null) {
                    Hint("Рецепт удалён")
                } else {
                    RecipeScreen(session, data, recipe, onBack = { onRoute(MenuRoutes.RECIPES) }, clock = clock)
                }
            }
            section == MenuRoutes.RECIPES -> RecipesScreen(session, data, recipesScroll, onOpen = { onRoute(MenuRoutes.recipe(it)) }, clock = clock)
            section == MenuRoutes.WANTS && !wide -> WantsScreen(session, data, wantsScroll, weekStart, clock)
            wide -> Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    WeekScreen(session, data, weekStart, weekShift, { weekShift = it }, weekScroll, grid = true)
                }
                VerticalDivider(thickness = 1.dp, color = SemsovetTheme.colors.line)
                Box(Modifier.width(320.dp).fillMaxHeight()) {
                    WantsScreen(session, data, wantsScroll, weekStart, clock)
                }
            }
            else -> WeekScreen(session, data, weekStart, weekShift, { weekShift = it }, weekScroll, grid = false)
        }
    }
}

// ——— Неделя ———

@Composable
private fun WeekScreen(
    session: Session,
    data: MenuData,
    weekStart: LocalDate,
    shift: Int,
    onShift: (Int) -> Unit,
    scroll: androidx.compose.foundation.ScrollState,
    grid: Boolean,
) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val week = MenuDays.weekDays(weekStart, data.days)
    val meals = Meal.of(data.snack)
    var opened by rememberSaveable(weekStart.toString()) { mutableStateOf(if (shift == 0) data.today.toString() else weekStart.toString()) }
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        WeekSwitch(weekStart, shift, onShift)
        if (!grid) WantStrip(session, data, weekStart)
        if (grid) {
            WeekGrid(data, week, meals) { date, meal -> sheets.show { DishSheet(session, data, date, meal) } }
        } else {
            week.forEach { day ->
                DayCard(
                    data, day, meals,
                    open = opened == day.date.toString(),
                    onToggle = { opened = if (opened == day.date.toString()) "" else day.date.toString() },
                    onCell = { meal -> sheets.show { DishSheet(session, data, day.date, meal) } },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            val repeat = MenuDays.repeatLastWeek(weekStart, data.days)
            if (repeat.isNotEmpty()) {
                TextAction("Повторить прошлую неделю", onClick = { scope.launch { session.menu.editDays(repeat) } }, modifier = Modifier.testTag(MENU_REPEAT_TAG))
            }
            val clear = MenuDays.clearWeek(weekStart, data.days)
            if (clear.isNotEmpty()) {
                TextAction("Очистить неделю", onClick = {
                    sheets.show {
                        ConfirmSheet("Очистить неделю?", "Блюда ${MenuDays.weekTitle(weekStart)} уберутся у всей семьи. Хотелки останутся.", "Очистить") {
                            scope.launch { session.menu.editDays(clear) }
                        }
                    }
                }, modifier = Modifier.testTag(MENU_CLEAR_TAG))
            }
        }
        SnackRow(data.snack) { session.setMenuSnack(it) }
    }
}

const val MENU_SNACK_TAG = "menu-snack"

/** «Перекус» — настройка этого телефона: четвёртая строка в дне между обедом и ужином. */
@Composable
private fun SnackRow(on: Boolean, onChange: (Boolean) -> Unit) {
    val colors = SemsovetTheme.colors
    Row(
        Modifier.fillMaxWidth().heightIn(min = Sizes.listItem).clip(Corners.card)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .testTag(MENU_SNACK_TAG).padding(horizontal = Spacing.l),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Перекус", style = SemsovetTheme.type.bodyLarge, color = colors.ink)
            Text("Ещё одна строка в каждом дне", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        }
        com.akenory.semsovet.ui.family.SwitchMark(on)
    }
}

@Composable
private fun WeekSwitch(weekStart: LocalDate, shift: Int, onShift: (Int) -> Unit) {
    val colors = SemsovetTheme.colors
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(Icons.Back, "Прошлая неделя", Modifier.testTag(MENU_PREV_TAG)) { onShift(shift - 1) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                when (shift) {
                    0 -> "Эта неделя"
                    1 -> "Следующая неделя"
                    -1 -> "Прошлая неделя"
                    else -> "Неделя"
                },
                style = SemsovetTheme.type.titleMedium, color = colors.ink,
            )
            Text(MenuDays.weekTitle(weekStart), style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        }
        RoundButton(Icons.Chevron, "Следующая неделя", Modifier.testTag(MENU_NEXT_TAG)) { onShift(shift + 1) }
    }
}

/** Хотелки полосой над днями (04-menu п. 4.2): нажатие — поставить в меню. */
@Composable
private fun WantStrip(session: Session, data: MenuData, weekStart: LocalDate) {
    val open = Wants.active(data.wants, WantSort.PLUS).filter { Wants.status(it, data.days, data.today) == WantStatus.Open }
    if (open.isEmpty()) return
    val sheets = LocalSheets.current
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        SectionTitle("Хотелки — нажмите, чтобы поставить в меню")
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            open.forEach { want ->
                val n = want.wanters.size
                Chip(if (n > 1) "${want.name} · $n" else want.name, false, { sheets.show { PlaceSheet(session, data, want, weekStart) } }, Modifier.testTag(wantPlaceTag(want.id)))
            }
        }
    }
}

/** День списком: заголовок, блюда коротко; раскрытый — приём пищи строкой с нажатием. */
@Composable
private fun DayCard(data: MenuData, day: MenuDay, meals: List<Meal>, open: Boolean, onToggle: () -> Unit, onCell: (Meal) -> Unit) {
    val colors = SemsovetTheme.colors
    val isToday = day.date == data.today
    Column(
        Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile)
            .then(if (isToday) Modifier.border(2.dp, colors.kumach, Corners.card) else Modifier)
            .testTag(menuDayTag(day.date)),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.listItem).clickable(role = Role.Button, onClickLabel = if (open) "Свернуть" else "Раскрыть", onClick = onToggle)
                .padding(horizontal = Spacing.l, vertical = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    (if (isToday) "Сегодня · " else "") + Dates.short(day.date),
                    style = SemsovetTheme.type.titleMedium, color = if (isToday) colors.kumachText else colors.ink,
                )
                if (!open) {
                    val summary = meals.mapNotNull { day.dishes[it]?.text }.joinToString(" · ")
                    Text(summary.ifEmpty { "Пока ничего" }, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Icon(if (open) Icons.Minus else Icons.Plus, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
        }
        if (open) {
            HorizontalDivider(thickness = 1.dp, color = colors.line)
            meals.forEach { meal ->
                val dish = day.dishes[meal]
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(menuCellTag(day.date, meal))
                        .clickable(role = Role.Button, onClickLabel = if (dish == null) "Добавить блюдо" else "Изменить") { onCell(meal) }
                        .padding(horizontal = Spacing.l, vertical = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                ) {
                    Text(meal.title, Modifier.width(84.dp), style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted)
                    Text(
                        dish?.text ?: "Добавить",
                        Modifier.weight(1f),
                        style = SemsovetTheme.type.bodyLarge,
                        color = if (dish == null) colors.kumachText else colors.ink,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (dish?.recipeId != null) Icon(Icons.Link, contentDescription = "С рецептом", tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
                }
            }
        }
    }
}

/** Вся неделя сеткой (разложенный Fold): строки — приёмы пищи, столбцы — дни. */
@Composable
private fun WeekGrid(data: MenuData, week: List<MenuDay>, meals: List<Meal>, onCell: (LocalDate, Meal) -> Unit) {
    val colors = SemsovetTheme.colors
    Column(Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile)) {
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.s)) {
            Spacer(Modifier.width(72.dp))
            week.forEach { day ->
                Text(
                    Dates.short(day.date),
                    Modifier.weight(1f).testTag(menuDayTag(day.date)),
                    style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = if (day.date == data.today) colors.kumachText else colors.ink,
                    textAlign = TextAlign.Center, maxLines = 1,
                )
            }
        }
        meals.forEach { meal ->
            HorizontalDivider(thickness = 1.dp, color = colors.line)
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                Text(
                    meal.title,
                    Modifier.width(72.dp).padding(Spacing.s),
                    style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted,
                )
                week.forEach { day ->
                    val dish = day.dishes[meal]
                    Box(
                        Modifier.weight(1f).fillMaxHeight().heightIn(min = 64.dp)
                            .background(if (day.date == data.today) colors.blush else colors.tile)
                            .testTag(menuCellTag(day.date, meal))
                            .clickable(role = Role.Button, onClickLabel = if (dish == null) "Добавить блюдо" else "Изменить") { onCell(day.date, meal) }
                            .padding(Spacing.xs),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (dish != null) {
                            Text(dish.text, style = SemsovetTheme.type.bodySmall, color = colors.ink, textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        } else {
                            Icon(Icons.Plus, contentDescription = null, tint = colors.outline, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        }
    }
}

// ——— Хотелки ———

@Composable
private fun WantsScreen(session: Session, data: MenuData, scroll: androidx.compose.foundation.ScrollState, weekStart: LocalDate, clock: () -> Long) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var text by rememberSaveable { mutableStateOf("") }
    var sort by rememberSaveable { mutableStateOf(WantSort.FRESH.name) }
    var history by rememberSaveable { mutableStateOf(false) }
    val sorting = WantSort.valueOf(sort)
    val active = Wants.active(data.wants, sorting)
    val cooked = Wants.history(data.wants)

    fun add() {
        val want = Wants.create(text, data.me, clock()) ?: return
        text = ""
        scope.launch { session.menu.saveWant(null, want) }
    }

    Column(Modifier.fillMaxSize()) {
        AddLine(text, { text = it.take(Wants.NAME_MAX) }, ::add, "Хочу… например, печёночный торт", Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs))
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.s, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            if (active.size > 1) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    WantSort.entries.forEach { s -> Chip(s.title, s == sorting, { sort = s.name }) }
                }
            }
            if (active.isEmpty()) Hint("Давно хочется чего-то вкусного? Запишите, пока помните — семья увидит")
            active.forEach { want -> WantCard(session, data, want, weekStart) }
            if (cooked.isNotEmpty()) {
                TextAction(if (history) "Скрыть приготовленное" else "Приготовлено · ${cooked.size}", onClick = { history = !history }, modifier = Modifier.testTag(MENU_HISTORY_TAG))
                if (history) {
                    cooked.forEach { want ->
                        Row(
                            Modifier.fillMaxWidth().clip(Corners.field).background(colors().sunken).heightIn(min = 56.dp).padding(start = Spacing.l, end = Spacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(want.name, Modifier.weight(1f), style = SemsovetTheme.type.bodyLarge, color = colors().ink)
                            TextAction("Вернуть", onClick = { scope.launch { session.menu.saveWant(want, Wants.restore(want)) } })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun colors() = SemsovetTheme.colors

/** Карточка хотелки: название, когда и статус, кто хочет; «+1» и «В меню». Нажатие — подробнее. */
@Composable
private fun WantCard(session: Session, data: MenuData, want: Want, weekStart: LocalDate) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val status = Wants.status(want, data.days, data.today)
    val statusText = Wants.statusText(status, data.today)
    val mine = want.author == data.me
    val plussed = data.me in want.plus
    Column(
        Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).testTag(wantTag(want.id))
            .clickable(role = Role.Button, onClickLabel = "Подробнее") { sheets.show { WantSheet(session, data, want) } }
            .padding(Spacing.card),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        Text(want.name, style = SemsovetTheme.type.titleMedium, color = colors.ink)
        val sub = listOfNotNull(want.whenNote.ifEmpty { null }, data.name(want.author)?.let { if (mine) "вы" else it }).joinToString(" · ")
        if (sub.isNotEmpty()) Text(sub, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        if (statusText != null) {
            Text(
                statusText,
                Modifier.clip(Corners.pill).background(colors.blush).padding(horizontal = Spacing.s, vertical = 2.dp),
                style = SemsovetTheme.type.labelSmall, color = colors.ink,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy((-8).dp)) {
                want.wanters.take(5).forEach { id -> Avatar(data.name(id) ?: "?", data.index(id), size = 28.dp) }
            }
            if (!mine) {
                Chip(if (plussed) "+1 · вы" else "+1", plussed, { scope.launch { session.menu.saveWant(want, Wants.togglePlus(want, data.me)) } }, Modifier.testTag(wantPlusTag(want.id)))
            }
            if (status == WantStatus.Open) {
                Chip("В меню", false, { sheets.show { PlaceSheet(session, data, want, weekStart) } }, Modifier.testTag(wantPlaceTag(want.id)))
            }
        }
    }
}

// ——— Рецепты ———

@Composable
private fun RecipesScreen(session: Session, data: MenuData, scroll: androidx.compose.foundation.ScrollState, onOpen: (String) -> Unit, clock: () -> Long) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    Column(
        Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        MainButton("Новый рецепт", onClick = { sheets.show { RecipeSheet(session, data, null, clock, onSaved = onOpen) } }, modifier = Modifier.fillMaxWidth().testTag(MENU_NEW_RECIPE_TAG))
        if (data.recipes.isEmpty()) Hint("Любимые рецепты семьи — с ингредиентами, которые одним нажатием уходят в покупки")
        data.recipes.forEach { recipe ->
            Row(
                Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).heightIn(min = Sizes.listItem).testTag(recipeTag(recipe.id))
                    .clickable(role = Role.Button) { onOpen(recipe.id) }.padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Column(Modifier.weight(1f)) {
                    Text(recipe.name, style = SemsovetTheme.type.titleMedium, color = colors.ink)
                    val sub = listOfNotNull(
                        recipe.ingredients.size.takeIf { it > 0 }?.let { com.akenory.semsovet.core.format.Plural.count(it, "ингредиент", "ингредиента", "ингредиентов") },
                        if (recipe.link.isNotEmpty()) "по ссылке" else null,
                    ).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                }
                Icon(Icons.Chevron, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
            }
        }
    }
}

@Composable
private fun RecipeScreen(session: Session, data: MenuData, recipe: Recipe, onBack: () -> Unit, clock: () -> Long) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val links = androidx.compose.ui.platform.LocalUriHandler.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = Spacing.screen, end = Spacing.screen, bottom = Spacing.xxl),
        verticalArrangement = Arrangement.spacedBy(Spacing.l),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Back, "К рецептам", Modifier) { onBack() }
            Text(recipe.name, Modifier.weight(1f), style = SemsovetTheme.type.titleLarge, color = colors.ink)
            RoundButton(Icons.Pencil, "Изменить", Modifier) { sheets.show { RecipeSheet(session, data, recipe, clock, onSaved = {}) } }
        }
        if (recipe.ingredients.isNotEmpty()) {
            MainButton("Ингредиенты в покупки", onClick = { sheets.show { IngredientsSheet(session, data, recipe) } }, modifier = Modifier.fillMaxWidth().testTag(INGREDIENTS_TO_SHOP_TAG))
            Column(Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).padding(Spacing.card), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionTitle("Ингредиенты")
                recipe.ingredients.forEach { Text("• $it", style = SemsovetTheme.type.bodyLarge, color = colors.ink) }
            }
        }
        if (recipe.steps.isNotEmpty()) {
            Column(Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).padding(Spacing.card), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                SectionTitle("Как готовить")
                Text(recipe.steps, style = SemsovetTheme.type.bodyLarge, color = colors.ink)
            }
        }
        if (recipe.link.isNotEmpty()) {
            TextAction("Открыть рецепт по ссылке", onClick = { runCatching { links.openUri(com.akenory.semsovet.core.gifts.Wishes.url(recipe.link)) } })
        }
    }
}

// ——— Общие мелочи ———

@Composable
internal fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = Spacing.xxl), contentAlignment = Alignment.Center) {
        Text(text, modifier = Modifier.widthIn(max = 320.dp), style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Box(
        modifier.size(Sizes.touch).clip(Corners.pill).clickable(role = Role.Button, onClickLabel = label, onClick = onClick).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(24.dp))
    }
}

/** Поле «Хочу…»: «+» Кумачом, «Готово» добавляет и очищает поле — как «Добавить…» в покупках. */
@Composable
internal fun AddLine(value: String, onChange: (String) -> Unit, onDone: () -> Unit, placeholder: String, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().testTag(MENU_WANT_ADD_TAG).semantics { contentDescription = "Добавить хотелку" },
        singleLine = true,
        textStyle = SemsovetTheme.type.bodyLarge.copy(color = colors.ink),
        cursorBrush = SolidColor(colors.kumach),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(Sizes.field).clip(Corners.field).background(colors.tile)
                    .border(1.5.dp, colors.outline, Corners.field).padding(horizontal = Spacing.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Icon(Icons.Plus, contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(22.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text(placeholder, style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    inner()
                }
            }
        },
    )
}

