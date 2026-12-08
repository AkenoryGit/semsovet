package com.akenory.semsovet.ui.shop

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.akenory.semsovet.core.family.Role as FamilyRole
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopListIcons
import com.akenory.semsovet.core.shop.ShopListMeta
import com.akenory.semsovet.core.shop.ShopListRecords
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopSection
import com.akenory.semsovet.core.shop.ShopSections
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.core.wire.ShopListInfo
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Avatar
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.ConfirmSheet
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.family.SheetError
import com.akenory.semsovet.ui.family.SheetTitle
import com.akenory.semsovet.ui.family.SwitchMark
import com.akenory.semsovet.ui.family.person
import com.akenory.semsovet.ui.family.rememberCall
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch

const val ITEM_NOTE_TAG = "shop-item-note"
const val LIST_NAME_TAG = "shop-list-name"
const val LIST_RENAME_TAG = "shop-list-rename"
const val LIST_MEMBERS_TAG = "shop-list-members"
const val LIST_ORDER_TAG = "shop-list-order"
const val SCREEN_ON_TAG = "shop-screen-on"
const val DOTS_TAG = "shop-dots"

fun memberSwitchTag(id: String) = "shop-member-$id"

/** Подписи значков списка — для чтения с экрана. */
private val IconNames = mapOf(
    ShopListIcons.CART to "Корзина",
    ShopListIcons.HOME to "Дом",
    ShopListIcons.PHARMACY to "Аптека",
    ShopListIcons.LEAF to "Дача",
    ShopListIcons.SUITCASE to "Поездка",
    ShopListIcons.GIFT to "Подарки",
)

/** Кто может быть в списке покупок: все в семье, кроме родственников и вышедших. */
internal fun shopPeople(members: List<MemberInfo>) = members.filter { !it.left && it.role != FamilyRole.RELATIVE }

/**
 * Долгое нажатие на плитку (03-shopping п. 3.2): уточнение, сколько, кто просил; «Готово» и «Удалить из списка».
 * Уходят только изменённые поля. Фото товара — потом.
 */
@Composable
internal fun ColumnScope.ItemSheet(session: Session, listId: String, item: ShopItem, people: List<MemberInfo>) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val colors = SemsovetTheme.colors
    var note by remember { mutableStateOf(item.note) }
    var count by remember { mutableStateOf(item.count) }
    var asked by remember { mutableStateOf(item.askedBy) }
    SheetTitle(item.name, ShopSections.of(item.section).name)
    TextInput("Уточнение", note, { note = it.take(ShopItems.NOTE_MAX) }, placeholder = "3,2 %, 1 кг, без сахара", tag = ITEM_NOTE_TAG)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Сколько", Modifier.weight(1f), style = SemsovetTheme.type.bodyLarge, color = colors.ink)
        StepButton(Icons.Minus, "Меньше", enabled = count > 1) { count-- }
        Text("$count шт", Modifier.widthIn(min = 64.dp), style = SemsovetTheme.type.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
        StepButton(Icons.Plus, "Больше", enabled = count < ShopItems.COUNT_MAX) { count++ }
    }
    if (people.size > 1) {
        Text("Кто просил", style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            people.forEach { person ->
                Chip(person.name, selected = asked == person.id, onClick = { asked = if (asked == person.id) null else person.id })
            }
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        MainButton("Готово", onClick = {
            val after = item.copy(note = ShopItems.cleanNote(note), count = count, askedBy = asked)
            scope.launch {
                session.shop.save(listId, item, after)
                sheets.hide()
            }
        }, modifier = Modifier.fillMaxWidth())
        TextAction("Удалить из списка", onClick = {
            scope.launch {
                session.shop.delete(listId, item.id)
                sheets.hide()
            }
        })
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Box(
        Modifier.size(Sizes.touch).clip(Corners.pill).background(colors.sunken)
            .clickable(enabled = enabled, role = Role.Button, onClickLabel = label, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (enabled) colors.ink else colors.outline, modifier = Modifier.size(22.dp))
    }
}

/**
 * «+ Список» (03-shopping п. 3.1): название, значок и кто видит — по умолчанию вся семья без родственников.
 * Id придумывает телефон и сразу пишет название в область нового списка.
 */
@Composable
internal fun ColumnScope.NewListSheet(session: Session, myId: String, members: List<MemberInfo>, existing: Int, onCreated: (String) -> Unit) {
    val sheets = LocalSheets.current
    val (call, run) = rememberCall()
    val eligible = shopPeople(members)
    var name by remember { mutableStateOf("") }
    var icon by remember { mutableStateOf(ShopListIcons.CART) }
    var chosen by remember { mutableStateOf(eligible.map { it.id }.toSet()) }
    var error by remember { mutableStateOf<String?>(null) }
    SheetTitle("Новый список", "Например, «Дача» или «К поездке»")
    TextInput("Название", name, { name = it.take(ShopListRecords.NAME_MAX); error = null }, placeholder = "Дача", tag = LIST_NAME_TAG)
    IconPicker(icon) { icon = it }
    if (eligible.size > 1) MembersPicker(members, eligible, myId, chosen) { chosen = it }
    SheetError(error ?: call.error)
    MainButton("Создать", busy = call.busy, modifier = Modifier.fillMaxWidth(), onClick = {
        val clean = ShopListRecords.cleanName(name)
        val me = members.firstOrNull { it.id == myId }
        error = if (clean == null) "Назовите список" else me?.let { ShopLists.create(it.person(), existing) }
        if (clean != null && error == null) {
            val id = Ids.newId()
            val list = if (eligible.all { it.id in chosen }) null else chosen.toList()
            run({
                session.family.createShopList(id, list).also { if (it is Outcome.Ok) session.shop.describe(id, name = clean, icon = icon) }
            }) {
                sheets.hide()
                onCreated(id)
            }
        }
    })
}

/** Название и значок списка: пишутся в его область, у всех, кто его видит. */
@Composable
internal fun ColumnScope.ListNameSheet(session: Session, meta: ShopListMeta) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf(meta.name) }
    var icon by remember { mutableStateOf(meta.icon) }
    var error by remember { mutableStateOf<String?>(null) }
    SheetTitle("Название и значок")
    TextInput("Название", name, { name = it.take(ShopListRecords.NAME_MAX); error = null }, tag = LIST_NAME_TAG, error = error)
    IconPicker(icon) { icon = it }
    MainButton("Сохранить", modifier = Modifier.fillMaxWidth(), onClick = {
        val clean = ShopListRecords.cleanName(name)
        if (clean == null) {
            error = "Назовите список"
        } else {
            scope.launch {
                session.shop.describe(meta.id, name = clean.takeIf { it != meta.name }, icon = icon.takeIf { it != meta.icon })
                sheets.hide()
            }
        }
    })
}

/** «Кто видит» список: себя не убрать; все отмеченные — «вся семья», и те, кто придёт потом, тоже. */
@Composable
internal fun ColumnScope.ListMembersSheet(session: Session, myId: String, members: List<MemberInfo>, info: ShopListInfo) {
    val sheets = LocalSheets.current
    val (call, run) = rememberCall()
    val eligible = shopPeople(members)
    var chosen by remember { mutableStateOf(if (info.everyone) eligible.map { it.id }.toSet() else info.members.toSet()) }
    var error by remember { mutableStateOf<String?>(null) }
    SheetTitle("Кто видит список", "Остальные его не увидят. Родственникам видны только подарки")
    MembersPicker(members, eligible, myId, chosen) { chosen = it; error = null }
    SheetError(error ?: call.error)
    MainButton("Сохранить", busy = call.busy, modifier = Modifier.fillMaxWidth(), onClick = {
        val list = if (eligible.all { it.id in chosen }) null else chosen
        val me = members.firstOrNull { it.id == myId }
        error = me?.let { ShopLists.changeMembers(it.person(), members.map { m -> m.person() }, info.members.toSet(), list) }
        if (error == null) run({ session.family.shopListMembers(info.id, list?.toList()) }) { sheets.hide() }
    })
}

/** Шесть значков списка в ряд: выбранный — Румянец и Кумач 2 dp. */
@Composable
private fun IconPicker(selected: String, onSelect: (String) -> Unit) {
    val colors = SemsovetTheme.colors
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        ShopListIcons.ALL.forEach { id ->
            val on = id == selected
            Box(
                Modifier.size(Sizes.touch).clip(Corners.iconTile).background(if (on) colors.blush else colors.tile)
                    .border(if (on) 2.dp else 1.5.dp, if (on) colors.kumach else colors.line, Corners.iconTile)
                    .clickable(role = Role.RadioButton) { onSelect(id) }
                    .semantics {
                        contentDescription = IconNames.getValue(id)
                        this.selected = on
                    },
                contentAlignment = Alignment.Center,
            ) {
                Icon(listIcon(id), contentDescription = null, tint = if (on) colors.kumachText else colors.ink, modifier = Modifier.size(24.dp))
            }
        }
    }
}

/** Люди с переключателями; себя выключить нельзя. Цвет аватара — по порядку вступления в семью. */
@Composable
private fun MembersPicker(members: List<MemberInfo>, eligible: List<MemberInfo>, myId: String, chosen: Set<String>, onChange: (Set<String>) -> Unit) {
    val colors = SemsovetTheme.colors
    Column {
        eligible.forEach { member ->
            val mine = member.id == myId
            val on = mine || member.id in chosen
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag(memberSwitchTag(member.id))
                    .toggleable(value = on, enabled = !mine, role = Role.Switch) { onChange(if (it) chosen + member.id else chosen - member.id) },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Avatar(member.name, members.indexOfFirst { it.id == member.id })
                Text(if (mine) "${member.name} (вы)" else member.name, Modifier.weight(1f), style = SemsovetTheme.type.bodyLarge, color = colors.ink)
                SwitchMark(on)
            }
        }
    }
}

/**
 * Настройки списка (03-shopping п. 3.1): название и значок, кто видит, порядок разделов, удалить (кроме
 * «Продуктов»); «Экран не гаснет» и точки «кто добавил» — на этом телефоне.
 */
@Composable
internal fun ListSettingsScreen(
    session: Session,
    myId: String,
    me: MemberInfo?,
    members: List<MemberInfo>,
    meta: ShopListMeta,
    info: ShopListInfo?,
    onBack: (() -> Unit)?,
    onOrder: () -> Unit,
    onDeleted: () -> Unit,
    scroll: ScrollState,
) {
    val sheets = LocalSheets.current
    val (call, run) = rememberCall()
    val who = when {
        info == null -> null
        info.everyone -> "Вся семья, кроме родственников"
        else -> info.members.mapNotNull { id -> members.firstOrNull { it.id == id }?.let { if (it.id == myId) "вы" else it.name } }.joinToString(", ")
    }
    val canDelete = info != null && me != null && ShopLists.delete(me.person(), meta.id, info.members.toSet()) == null
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Настройки списка", onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            Group {
                ListRow(
                    "Название и значок", meta.name,
                    leading = { RowIcon(listIcon(meta.icon)) },
                    modifier = Modifier.testTag(LIST_RENAME_TAG),
                    onClick = { sheets.show { ListNameSheet(session, meta) } },
                )
                if (info != null && who != null) {
                    ListRow(
                        "Кто видит", who,
                        leading = { RowIcon(Icons.User) },
                        modifier = Modifier.testTag(LIST_MEMBERS_TAG),
                        onClick = { sheets.show { ListMembersSheet(session, myId, members, info) } },
                    )
                }
                ListRow(
                    "Порядок разделов",
                    ShopSections.order(meta.sections).take(3).joinToString(", ") { it.name.lowercase() }.replaceFirstChar { it.uppercase() } + "…",
                    leading = { RowIcon(Icons.Grip) },
                    modifier = Modifier.testTag(LIST_ORDER_TAG),
                    onClick = onOrder,
                )
            }
            // Эти две — на этом телефоне, для всех списков (03-shopping п. 3.2, 3.4).
            val screenOn by session.screenOn.collectAsState()
            val dots by session.shopDots.collectAsState()
            SectionTitle("На этом телефоне")
            Group {
                ListRow(
                    "Экран не гаснет", "Пока открыты «Покупки»",
                    leading = { RowIcon(Icons.Phone) },
                    modifier = Modifier.testTag(SCREEN_ON_TAG),
                    onClick = { session.setScreenOn(!screenOn) },
                    trailing = { SwitchMark(screenOn) },
                )
                ListRow(
                    "Точки «кто добавил»", "Цвет человека в углу плитки",
                    leading = { RowIcon(Icons.User) },
                    modifier = Modifier.testTag(DOTS_TAG),
                    onClick = { session.setShopDots(!dots) },
                    trailing = { SwitchMark(dots) },
                )
            }
            SheetError(call.error)
            if (canDelete) {
                TextAction("Удалить список", onClick = {
                    sheets.show {
                        ConfirmSheet(
                            "Удалить «${meta.name}»?",
                            "Список и всё, что в нём, пропадут у всех, кто его видит",
                            "Удалить",
                        ) { run({ session.family.deleteShopList(meta.id) }) { onDeleted() } }
                    }
                })
            }
        }
    }
}

fun sectionTag(id: String) = "shop-section-$id"

/**
 * Свой товар (макет 0.6, 03-shopping п. 3.3): его нет в каталоге — раздел выбирают один раз, дальше он берётся из
 * истории. Закрыли шторку — товар остаётся в «Другом».
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.SectionSheet(session: Session, listId: String, item: ShopItem) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    SheetTitle(item.name, "Такого товара нет в каталоге. В какой раздел его класть?")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        ShopSections.ALL.forEach { section ->
            Chip(section.name, selected = section.id == item.section, modifier = Modifier.testTag(sectionTag(section.id)), onClick = {
                scope.launch {
                    session.shop.save(listId, item, item.copy(section = section.id))
                    sheets.hide()
                }
            })
        }
    }
}

/**
 * Порядок разделов (макет 0.6, 03-shopping п. 3.2): перетаскиванием за точки — под свой магазин, сверху то, что у
 * входа. Пишется в запись списка — порядок общий для всех, кто его видит. Для чтения с экрана — «Выше» и «Ниже».
 */
@Composable
internal fun SectionOrderScreen(session: Session, meta: ShopListMeta, onBack: () -> Unit, scroll: ScrollState) {
    val colors = SemsovetTheme.colors
    val scope = rememberCoroutineScope()
    val saved = ShopSections.order(meta.sections)
    var order by remember(meta.sections) { mutableStateOf(saved) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val gap = Spacing.s
    val step = with(LocalDensity.current) { (Sizes.listItem + gap).toPx() }

    fun save(list: List<ShopSection>) {
        scope.launch { session.shop.describe(meta.id, sections = list.joinToString(",") { it.id }) }
    }

    fun move(from: Int, to: Int) {
        if (to !in order.indices) return
        order = ShopSections.order(ShopSections.moved(order, from, to))
        save(order)
    }

    fun settle(id: String) {
        var i = order.indexOfFirst { it.id == id }
        while (offset > step / 2 && i < order.lastIndex) {
            order = ShopSections.order(ShopSections.moved(order, i, i + 1))
            offset -= step
            i++
        }
        while (offset < -step / 2 && i > 0) {
            order = ShopSections.order(ShopSections.moved(order, i, i - 1))
            offset += step
            i--
        }
    }

    fun drop() {
        dragged = null
        offset = 0f
        if (order != saved) save(order)
    }

    Column(Modifier.fillMaxSize()) {
        BackTopBar("Порядок разделов", onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            Text("Потяните за точки справа: сверху — то, что у входа в ваш магазин", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
            order.forEachIndexed { index, section ->
                key(section.id) {
                    Row(
                        Modifier.fillMaxWidth().height(Sizes.listItem).testTag(sectionTag(section.id))
                            .zIndex(if (dragged == section.id) 1f else 0f)
                            .graphicsLayer { translationY = if (dragged == section.id) offset else 0f }
                            .clip(Corners.field).background(colors.tile).padding(start = Spacing.l),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(section.name, Modifier.weight(1f), style = SemsovetTheme.type.bodyLarge, color = colors.ink)
                        Box(
                            Modifier.size(Sizes.touch)
                                .pointerInput(section.id) {
                                    detectVerticalDragGestures(
                                        onDragStart = { dragged = section.id; offset = 0f },
                                        onDragEnd = { drop() },
                                        onDragCancel = { drop() },
                                    ) { change, dy ->
                                        change.consume()
                                        offset += dy
                                        settle(section.id)
                                    }
                                }
                                .semantics(mergeDescendants = true) {
                                    contentDescription = "Перетащить «${section.name}»"
                                    customActions = listOfNotNull(
                                        CustomAccessibilityAction("Выше") { move(index, index - 1); true }.takeIf { index > 0 },
                                        CustomAccessibilityAction("Ниже") { move(index, index + 1); true }.takeIf { index < order.lastIndex },
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Icons.Grip, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
                        }
                    }
                }
            }
        }
    }
}
