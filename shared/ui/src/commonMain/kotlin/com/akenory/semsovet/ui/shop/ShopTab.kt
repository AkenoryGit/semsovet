package com.akenory.semsovet.ui.shop

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.ui.unit.sp
import com.akenory.semsovet.core.shop.ShopCatalog
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopListIcons
import com.akenory.semsovet.core.shop.ShopListMeta
import com.akenory.semsovet.core.shop.ShopListRecords
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopLive
import com.akenory.semsovet.core.shop.ShopSections
import com.akenory.semsovet.core.shop.ShopSuggestion
import com.akenory.semsovet.core.shop.ShopTrips
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.sync.SyncStatus
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.family.person
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TabIcons
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.PersonColors
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val SHOP_ADD_TAG = "shop-add"
const val SHOP_SETTINGS_TAG = "shop-settings"
const val SHOP_NEW_LIST_TAG = "shop-new-list"
const val SHOP_GO_TAG = "shop-go"
const val SHOP_LIVE_TAG = "shop-live"

fun shopTileTag(id: String) = "shop-tile-$id"

fun shopListTag(id: String) = "shop-list-$id"

/**
 * Что открыто в «Покупках» — строкой, над веткой «широкий / узкий»: «<список>» — его плитки ("" — «Продукты»),
 * «<список>/settings» — настройки списка, «<список>/order» — порядок разделов. Выбранный список живёт здесь же, поэтому переживает и сложение Fold,
 * и переход на другую вкладку.
 */
object ShopRoutes {
    private const val SETTINGS = "/settings"
    private const val ORDER = "/order"

    fun list(route: String): String = route.substringBefore('/').ifEmpty { ShopLists.PRODUCTS }

    fun settings(listId: String) = listId + SETTINGS

    fun order(listId: String) = listId + ORDER

    fun isOrder(route: String) = route.endsWith(ORDER)

    /** Открыты настройки списка или порядок разделов: системная «Назад» ведёт вверх, а не на Главную. */
    fun isOpen(route: String) = '/' in route

    /** «Назад»: из порядка разделов — в настройки, из настроек — к плиткам того же списка. */
    fun up(route: String): String = if (isOrder(route)) settings(list(route)) else route.substringBefore('/')
}

/** Значок списка (03-shopping п. 3.1): корзина, дом, аптека, лист, чемодан, подарок. */
internal fun listIcon(icon: String): ImageVector = when (icon) {
    ShopListIcons.HOME -> TabIcons.Home
    ShopListIcons.PHARMACY -> Icons.Cross
    ShopListIcons.LEAF -> Icons.Leaf
    ShopListIcons.SUITCASE -> Icons.Suitcase
    ShopListIcons.GIFT -> Icons.Gift
    else -> TabIcons.Shop
}

/**
 * Вкладка «Покупки» (03-shopping п. 3.1–3.2): списки чипами, поле «Добавить…», «Нужно купить» плитками по разделам
 * и «Недавно купленное». Нажатие на плитку — куплено или снова нужно, долгое — уточнение, сколько, кто просил.
 * На разложенном Fold «Недавно купленное» (или настройки списка) — справа. Товары, ввод и прокрутка хранятся здесь,
 * над веткой по ширине.
 */
@Composable
fun ShopTab(session: Session, account: Account, route: String, onRoute: (String) -> Unit, clock: () -> Long) {
    val familyState by session.family.state.collectAsState()
    val family = familyState?.family
    val members = family?.members.orEmpty()
    val me = members.firstOrNull { it.id == account.personId }
    val infos = family?.shopLists.orEmpty()
    val listIds = infos.map { it.id }.ifEmpty { listOf(ShopLists.PRODUCTS) }
    val familyKey = account.personId to family?.id
    val itemsFlow = remember(familyKey, listIds) { session.shop.itemsOf(listIds) }
    val items by itemsFlow.collectAsState(emptyMap())
    val metaFlow = remember(familyKey, listIds) { session.shop.lists(listIds) }
    val metas by metaFlow.collectAsState(emptyMap())

    val listId = ShopRoutes.list(route).takeIf { it in listIds } ?: listIds.first()
    val meta = metas[listId] ?: ShopListRecords.parse(listId, null)
    val listItems = items[listId].orEmpty()
    val dots by session.shopDots.collectAsState()
    val screenOn by session.screenOn.collectAsState()
    val sync by session.syncStatus.collectAsState()
    // Точка «кто добавил» — цветом человека, по порядку вступления в семью, как аватар; можно выключить.
    val colorOf: (String?) -> Color? = { id ->
        members.indexOfFirst { it.id == id }.takeIf { it >= 0 && dots }?.let { PersonColors[it % PersonColors.size] }
    }
    val nameOf: (String?) -> String? = { id -> members.firstOrNull { it.id == id }?.name }
    val phone = LocalPhone.current
    // Экран не гаснет, пока открыты «Покупки» (03-shopping п. 3.4).
    DisposableEffect(screenOn) {
        phone.keepScreenOn(screenOn)
        onDispose { phone.keepScreenOn(false) }
    }
    // Живая полоска: список изменил другой, пока он открыт, — «Аня · добавлено: сметана, 15 %» на 4 секунды.
    var live by remember { mutableStateOf<String?>(null) }
    val names by rememberUpdatedState(members.associate { it.id to it.name })
    LaunchedEffect(listId, familyKey) {
        live = null
        var previous: List<ShopItem>? = null
        session.shop.items(listId).collect { now ->
            previous?.let { ShopLive.note(it, now, account.personId) { id -> names[id] } }?.let { live = it }
            previous = now
        }
    }
    LaunchedEffect(live) {
        if (live != null) {
            delay(LIVE_MS)
            live = null
        }
    }

    var text by rememberSaveable(listId) { mutableStateOf("") }
    val scroll = remember(listId) { ScrollState(0) }
    val recentScroll = remember(listId) { ScrollState(0) }
    val settingsScroll = rememberScrollState()
    val orderScroll = rememberScrollState()
    val wide = LocalWide.current
    val open = ShopRoutes.isOpen(route)
    // История — всё, что семья добавляла во все свои списки: свой товар помнит выбранный раздел.
    val history = items.values.flatten()
    val suggestions = remember(text, history, listItems) {
        if (text.isBlank()) emptyList() else ShopCatalog.suggest(text, history, listItems.filter { it.need }.map { it.id }.toSet())
    }
    val scope = rememberCoroutineScope()
    val sheets = LocalSheets.current

    fun add(name: String, note: String, section: String?) {
        val existing = listItems.firstOrNull { it.id == ShopItems.idFor(name) }
        val known = section ?: existing?.section ?: ShopCatalog.sectionFor(name, history)
        val after = ShopItems.add(existing, name, note, account.personId, known ?: ShopSections.OTHER)
        text = ""
        scope.launch { session.shop.save(listId, existing, after) }
        // Товара нет ни в каталоге, ни в истории — раздел спрашиваем один раз (03-shopping п. 3.3).
        if (existing == null && known == null) sheets.show { SectionSheet(session, listId, after) }
    }

    fun addTyped() {
        val (name, note) = ShopItems.input(text) ?: return
        add(name, note, null)
    }

    fun toggle(item: ShopItem) {
        scope.launch { session.shop.save(listId, item, ShopItems.toggle(item, account.personId, clock())) }
    }

    fun edit(item: ShopItem) {
        val info = infos.firstOrNull { it.id == listId }
        sheets.show { ItemSheet(session, listId, item, shopPeople(members).filter { info == null || it.id in info.members }) }
    }

    val tiles = TileActions(colorOf, nameOf, ::toggle, ::edit)

    // Настройки и порядок разделов: на узком — поверх плиток, на широком — справа.
    @Composable
    fun Opened(back: Boolean) {
        if (ShopRoutes.isOrder(route)) {
            SectionOrderScreen(session, meta, onBack = { onRoute(ShopRoutes.up(route)) }, scroll = orderScroll)
        } else {
            ListSettingsScreen(
                session, account.personId, me, members, meta, infos.firstOrNull { it.id == listId },
                onBack = if (back) ({ onRoute(ShopRoutes.up(route)) }) else null,
                onOrder = { onRoute(ShopRoutes.order(listId)) },
                onDeleted = { onRoute(ShopLists.PRODUCTS) },
                scroll = settingsScroll,
            )
        }
    }

    TwoPane(
        list = {
            if (open && !wide) {
                Opened(back = true)
            } else {
                Box(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxSize()) {
                        Row(Modifier.fillMaxWidth().padding(end = Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                            TopBar("Покупки", Modifier.weight(1f))
                            val now = clock()
                            if (ShopTrips.canGo(meta, account.personId, now)) {
                                GoButton { scope.launch { session.shop.goShopping(listId, account.personId, clock()) } }
                            }
                            BarButton(Icons.Sliders, "Настройки списка", Modifier.testTag(SHOP_SETTINGS_TAG), selected = wide && open) {
                                onRoute(if (open) listId else ShopRoutes.settings(listId))
                            }
                        }
                        ListChips(listIds, metas, items, listId, canAdd = me != null && ShopLists.create(me.person(), infos.size) == null,
                            onSelect = { onRoute(if (wide && open) ShopRoutes.settings(it) else it) },
                            onNew = {
                                sheets.show {
                                    NewListSheet(session, account.personId, members, infos.size) { onRoute(it) }
                                }
                            },
                        )
                        StoreBanners(meta, account.personId, clock(), offline = sync == SyncStatus.OFFLINE, nameOf = nameOf)
                        AddField(text, onChange = { text = it }, onDone = ::addTyped, modifier = Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.s))
                        Column(
                            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)
                                .padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = Spacing.xxl),
                            verticalArrangement = Arrangement.spacedBy(Spacing.l),
                        ) {
                            if (suggestions.isNotEmpty()) Suggestions(suggestions) { add(it.name, it.note, it.section) }
                            NeedTiles(listItems, meta, tiles)
                            if (!wide) RecentTiles(listItems, tiles)
                        }
                    }
                    live?.let { LiveStrip(it, Modifier.align(Alignment.BottomCenter).padding(Spacing.l)) }
                }
            }
        },
        detail = {
            if (open) {
                Opened(back = false)
            } else {
                Column(
                    Modifier.fillMaxSize().verticalScroll(recentScroll).padding(Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.l),
                ) {
                    if (ShopItems.recent(listItems).isEmpty()) {
                        Hint("Здесь появится купленное — нажмите на плитку, и товар снова нужен")
                    } else {
                        RecentTiles(listItems, tiles)
                    }
                }
            }
        },
    )
}

/** Что делать с плиткой: цвет и имя того, кто добавил, нажатие и долгое нажатие. */
private class TileActions(
    val colorOf: (String?) -> Color?,
    val nameOf: (String?) -> String?,
    val onToggle: (ShopItem) -> Unit,
    val onEdit: (ShopItem) -> Unit,
)

/** Списки чипами (03-shopping п. 3.1): название и сколько нужно купить; последним — «+ Список». */
@Composable
private fun ListChips(
    ids: List<String>,
    metas: Map<String, ShopListMeta>,
    items: Map<String, List<ShopItem>>,
    selected: String,
    canAdd: Boolean,
    onSelect: (String) -> Unit,
    onNew: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = Spacing.screen),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        ids.forEach { id ->
            val name = (metas[id] ?: ShopListRecords.parse(id, null)).name
            val n = ShopItems.needCount(items[id].orEmpty())
            ShopChip(if (n > 0) "$name · $n" else name, selected = id == selected, onClick = { onSelect(id) }, modifier = Modifier.testTag(shopListTag(id)))
        }
        if (canAdd) ShopChip("Список", selected = false, onClick = onNew, icon = Icons.Plus, modifier = Modifier.testTag(SHOP_NEW_LIST_TAG))
    }
}

/** Чип списка: как общий `Chip`, но со значком «+» у «Список». */
@Composable
private fun ShopChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val colors = SemsovetTheme.colors
    Box(
        modifier.heightIn(min = Sizes.button).clickable(role = if (icon == null) Role.RadioButton else Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier
                .heightIn(min = 40.dp)
                .clip(Corners.pill)
                .background(if (selected) colors.blush else colors.tile)
                .border(if (selected) 2.dp else 1.5.dp, if (selected) colors.kumach else colors.line, Corners.pill)
                .padding(start = if (icon != null) Spacing.m else Spacing.l, end = Spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            if (icon != null) Icon(icon, contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(18.dp))
            Text(text, style = SemsovetTheme.type.bodyMedium, color = colors.ink, maxLines = 1)
        }
    }
}

/** Поле «Добавить…» (макет 0.6): «+» Кумачом, ввод крупно; «Готово» на клавиатуре добавляет и очищает поле. */
@Composable
private fun AddField(value: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    BasicTextField(
        value = value,
        onValueChange = { onChange(it.take(ShopItems.NAME_MAX + ShopItems.NOTE_MAX)) },
        modifier = modifier.fillMaxWidth().testTag(SHOP_ADD_TAG).semantics { contentDescription = "Добавить товар" },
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
                    if (value.isEmpty()) Text("Добавить…", style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted)
                    inner()
                }
            }
        },
    )
}

/** «Нужно купить» по разделам; пустой список — подсказка вместо плиток. */
@Composable
private fun NeedTiles(items: List<ShopItem>, meta: ShopListMeta, actions: TileActions) {
    val groups = ShopItems.groups(items, ShopSections.order(meta.sections))
    if (groups.isEmpty()) {
        Hint(if (items.isEmpty()) "Напишите выше, что купить: «молоко 2», «хлеб»" else "Всё куплено")
        return
    }
    groups.forEach { group ->
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SectionTitle(group.section.name)
            TileGrid(group.items, actions)
        }
    }
}

@Composable
private fun RecentTiles(items: List<ShopItem>, actions: TileActions) {
    val recent = ShopItems.recent(items)
    if (recent.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        SectionTitle("Недавно купленное")
        TileGrid(recent, actions)
    }
}

/** Плитки по три в ряд, одной высоты в ряду. */
@Composable
private fun TileGrid(items: List<ShopItem>, actions: TileActions) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        items.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                row.forEach { item ->
                    Tile(item, actions.colorOf(item.addedBy), actions.nameOf(item.addedBy), { actions.onToggle(item) }, { actions.onEdit(item) }, Modifier.weight(1f).fillMaxHeight())
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/**
 * Плитка товара (макет 0.6): «нужно купить» — Кумач, «куплено» — Подложка. Значок из каталога, у своего товара —
 * первая буква; название до двух строк, уточнение мелко; точка в углу — кто добавил.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Tile(item: ShopItem, dot: Color?, who: String?, onClick: () -> Unit, onLong: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    val bg = if (item.need) colors.kumach else colors.sunken
    val fg = if (item.need) colors.onKumach else colors.ink
    val detail = item.detail
    Box(
        modifier
            .heightIn(min = 92.dp)
            .clip(Corners.shopTile)
            .background(bg)
            .combinedClickable(
                onClickLabel = if (item.need) "Куплено" else "Снова нужно",
                onLongClickLabel = "Уточнить",
                onLongClick = onLong,
                onClick = onClick,
            )
            .testTag(shopTileTag(item.id))
            .semantics(mergeDescendants = true) {
                contentDescription = listOfNotNull(item.name, detail.ifEmpty { null }, who?.let { "добавил $it" }).joinToString(", ")
            },
    ) {
        Column(
            Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 12.dp, bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ProductMark(item.name, ShopCatalog.find(item.name)?.icon, fg, 32.dp)
            Text(
                item.name,
                style = SemsovetTheme.type.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = fg,
                maxLines = if (detail.isEmpty()) 2 else 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
            )
            if (detail.isNotEmpty()) {
                Text(detail, style = SemsovetTheme.type.bodySmall.copy(lineHeight = 18.sp), color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (dot != null) {
            Box(
                Modifier.align(Alignment.TopEnd).padding(6.dp).size(14.dp).clip(CircleShape)
                    .background(if (item.need) colors.onKumach else colors.tile).padding(2.dp).clip(CircleShape).background(dot),
            )
        }
    }
}

/** Значок товара из каталога или первая буква названия — на плитке и в подсказке. */
@Composable
internal fun ProductMark(name: String, icon: String?, tint: Color, size: androidx.compose.ui.unit.Dp) {
    val vector = ProductIcons.of(icon)
    if (vector != null) {
        Icon(vector, contentDescription = null, tint = tint, modifier = Modifier.size(size))
    } else {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            Text(
                name.take(1).uppercase(),
                style = SemsovetTheme.type.headlineSmall.copy(fontSize = (size.value * 0.75f).sp, lineHeight = size.value.sp, fontWeight = FontWeight.Bold),
                color = tint,
            )
        }
    }
}

fun suggestionTag(name: String) = "shop-suggestion-$name"

/**
 * Подсказки при вводе (макет 0.6): строки 64 dp — значок на Кумаче, название, уточнение меткой Румянцем и «+».
 * Нажатие добавляет товар с разделом из каталога или истории.
 */
@Composable
private fun Suggestions(list: List<ShopSuggestion>, onPick: (ShopSuggestion) -> Unit) {
    val colors = SemsovetTheme.colors
    Column(Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile)) {
        list.forEach { s ->
            Row(
                Modifier.fillMaxWidth().heightIn(min = 64.dp).testTag(suggestionTag(s.name))
                    .clickable(role = Role.Button, onClickLabel = "Добавить") { onPick(s) }
                    .padding(horizontal = Spacing.l),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Box(Modifier.size(Sizes.avatar).clip(Corners.field).background(colors.kumach), contentAlignment = Alignment.Center) {
                    ProductMark(s.name, s.icon, colors.onKumach, 24.dp)
                }
                Text(s.name, Modifier.weight(1f), style = SemsovetTheme.type.bodyLarge, color = colors.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (s.note.isNotEmpty()) {
                    Text(
                        s.note,
                        Modifier.clip(Corners.pill).background(colors.blush).padding(horizontal = Spacing.s, vertical = 2.dp),
                        style = SemsovetTheme.type.labelSmall,
                        color = colors.ink,
                    )
                }
                Icon(Icons.Plus, contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(22.dp))
            }
        }
    }
}

private const val LIVE_MS = 4_000L

/** «Иду в магазин» (макет 0.6): обычная кнопка в верхней панели, не красная — красное на экране плитки. */
@Composable
private fun GoButton(onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Box(
        Modifier.heightIn(min = Sizes.touch).testTag(SHOP_GO_TAG).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.heightIn(min = 40.dp).clip(Corners.pill).border(1.5.dp, colors.outline, Corners.pill).padding(start = Spacing.m, end = Spacing.l),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Icon(Icons.Bag, contentDescription = null, tint = colors.ink, modifier = Modifier.size(18.dp))
            Text("Иду в магазин", style = SemsovetTheme.type.labelMedium, color = colors.ink, maxLines = 1)
        }
    }
}

/**
 * Плашки над полем (макеты 0.6): нет связи — отмечать можно, всё уйдёт само; сам нажал «Иду в магазин» — семья
 * видит; другой в магазине — «Аня в магазине — добавьте, что нужно».
 */
@Composable
private fun StoreBanners(meta: ShopListMeta, me: String, now: Long, offline: Boolean, nameOf: (String?) -> String?) {
    val shoppers = ShopTrips.shoppers(meta, me, now).mapNotNull(nameOf)
    val lines = buildList {
        if (offline) add("Нет связи. Отмечайте как обычно — отправим, когда появится сеть." to Icons.CloudOff)
        if (!ShopTrips.canGo(meta, me, now)) add("Семья видит, что вы в магазине" to Icons.Bag)
        if (shoppers.isNotEmpty()) add("${shoppers.joinToString(" и ")} в магазине — добавьте, что нужно" to Icons.Bag)
    }
    if (lines.isEmpty()) return
    val colors = SemsovetTheme.colors
    Column(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        lines.forEach { (text, icon) ->
            Row(
                Modifier.fillMaxWidth().clip(Corners.field).background(colors.blush).heightIn(min = 48.dp).padding(horizontal = Spacing.l, vertical = Spacing.s),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Icon(icon, contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(20.dp))
                Text(text, style = SemsovetTheme.type.bodySmall, color = colors.ink)
            }
        }
    }
}

/** Живая отметка другого человека (макет 0.6): короткая тёмная полоска снизу. */
@Composable
private fun LiveStrip(text: String, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    Box(
        modifier.fillMaxWidth().heightIn(min = 52.dp).clip(Corners.field).background(colors.ink).testTag(SHOP_LIVE_TAG)
            .padding(horizontal = Spacing.l, vertical = Spacing.s),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = SemsovetTheme.type.bodyMedium, color = colors.onInk)
    }
}

/** Кнопка в верхней панели: значок 24 dp в круге 48 dp. */
@Composable
internal fun BarButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, selected: Boolean = false, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Box(
        modifier.size(Sizes.touch).clip(Corners.pill).background(if (selected) colors.blush else Color.Transparent)
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(24.dp))
    }
}

@Composable
internal fun Hint(text: String) {
    Box(Modifier.fillMaxWidth().padding(vertical = Spacing.xxl), contentAlignment = Alignment.Center) {
        Text(text, modifier = Modifier.widthIn(max = 320.dp), style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted, textAlign = TextAlign.Center)
    }
}
