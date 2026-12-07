package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.Role as FamilyRole
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.SecretRecord
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.PriceLimit
import com.akenory.semsovet.core.gifts.WishFilter
import com.akenory.semsovet.core.gifts.WishFilters
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.gifts.WishSort
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.datetime.TimeZone
import kotlinx.coroutines.launch
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.family.Upcoming
import com.akenory.semsovet.core.family.ImportantDates
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.ColumnScope

const val BUDGET_TAG = "budget"
const val BUDGET_FIELD_TAG = "budget_field"
const val WISH_CARD_TAG = "wish_card"

fun linkTag(index: Int) = "wish-link-$index"

/**
 * Чужой список (02-gifts п. 2.1, шаг 2.3): сверху повод и «Аня не видит голоса, брони и комментарии», дальше
 * желания по её порядку — номер, фото, название, цена. Желание ребёнка без названия у взрослых помечено «Новое».
 * Список ребёнка и профиля без телефона правят и взрослые ([canEdit]): главная кнопка — «Желание» в его список.
 * В карточке — голоса и «Берёт Паша» / «Скидываются» / «Куплено» (шаг 2.4); фильтры и сортировки — 2.5.
 */
@Composable
fun PersonListScreen(
    session: Session,
    member: MemberInfo,
    wishes: List<Wish>,
    occasion: Upcoming?,
    last: Upcoming?,
    budgets: Map<String, Long>,
    canEdit: Boolean,
    secrets: Map<String, WishSecret>,
    people: GiftPeople,
    zone: TimeZone,
    filter: WishFilter,
    onFilter: (WishFilter) -> Unit,
    onBack: (() -> Unit)?,
    onOpen: (Wish) -> Unit,
    scroll: ScrollState,
) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val categories = LocalWishCategories.current
    // «Подарено» — куплено до прошедшего повода; через 14 дней после него — в «Исполнено», как и полученное (шаг 2.6).
    val gifted = wishes.filter { w ->
        val secret = secrets[w.id]
        GiftSecrets.gifted(secret, secret?.boughtAt?.takeIf { it > 0 }?.let { Dates.day(it, zone) }, last?.next)
    }.map { it.id }.toSet()
    val archived = wishes.filter { it.done != null || (it.id in gifted && (last?.inDays ?: 0) > ImportantDates.RECEIVED_DAYS) }
    val archivedIds = archived.map { it.id }.toSet()
    val listed = Wishes.active(wishes).filter { it.id !in archivedIds }
    val shown = WishFilters.apply(Wishes.active(wishes), secrets, filter).filter { it.wish.id !in archivedIds }
    var showDone by rememberSaveable(member.id) { mutableStateOf(false) }
    val budget = occasion?.let { budgets[it.date.id] }
    val child = member.role == FamilyRole.CHILD
    Column(Modifier.fillMaxSize()) {
        BackTopBar(member.name, onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Column(Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (occasion != null) {
                        Text(ImportantDates.occasionText(occasion), style = SemsovetTheme.type.titleMedium, color = colors.ink)
                        budget?.let { Text(GiftSecrets.budgetText(it).replaceFirstChar(Char::uppercase), style = SemsovetTheme.type.bodyMedium, color = colors.kumachText) }
                    }
                    Text("${member.name} не видит голоса, брони, бюджет и комментарии", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
                }
                if (occasion != null) {
                    TextAction(
                        if (budget == null) "Задать бюджет" else "Изменить бюджет",
                        onClick = { sheets.show { BudgetSheet(session, member, occasion, budget) } },
                        modifier = Modifier.offset(x = (-12).dp).testTag(BUDGET_TAG),
                    )
                }
                if (listed.isEmpty()) {
                    Text(
                        if (canEdit) "Список пока пустой — можно добавить желание." else "Список пока пустой.",
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                        style = SemsovetTheme.type.bodyMedium,
                        color = colors.inkMuted,
                    )
                }
                // Фильтры — когда есть из чего выбирать (от трёх желаний).
                if (listed.size >= 3) Filters(listed, categories, filter, onFilter)
                if (listed.isNotEmpty() && shown.isEmpty()) {
                    Text(
                        "Под эти условия ничего нет.",
                        modifier = Modifier.padding(horizontal = Spacing.xs),
                        style = SemsovetTheme.type.bodyMedium,
                        color = colors.inkMuted,
                    )
                }
                shown.forEach { (number, wish) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(Corners.card)
                            .background(colors.tile)
                            .clickable(role = Role.Button) { onOpen(wish) }
                            .heightIn(min = 72.dp)
                            .padding(horizontal = Spacing.m, vertical = Spacing.m)
                            .testTag(wishTag(wish.id)),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                    ) {
                        Text(
                            number.toString(),
                            modifier = Modifier.width(30.dp),
                            style = SemsovetTheme.type.headlineSmall,
                            color = colors.kumachText,
                            textAlign = TextAlign.Center,
                        )
                        WishThumb(session, wish.photos)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.titleMedium, color = colors.ink)
                            Wishes.subtitle(wish)?.let { Text(it, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted) }
                            // Тайное — в строке: голоса и кто берёт (у получателя этих записей нет).
                            val secret = secrets[wish.id]
                            val votes = secret?.voters?.size ?: 0
                            listOfNotNull(
                                GiftSecrets.votesText(votes).takeIf { votes > 0 }?.let { if (people.me in secret!!.voters) "$it, ваш тоже" else it },
                                GiftSecrets.status(secret, wish.price, people.me, gifted = wish.id in gifted, name = people::name),
                            ).joinToString(" · ").takeIf { it.isNotEmpty() }?.let {
                                Text(it, style = SemsovetTheme.type.bodySmall, color = colors.kumachText)
                            }
                        }
                        if (Wishes.isNew(wish)) NewMark()
                    }
                }
                if (archived.isNotEmpty()) {
                    TextAction(
                        if (showDone) "Скрыть исполненные" else "Исполнено: ${archived.size}",
                        onClick = { showDone = !showDone },
                        modifier = Modifier.offset(x = (-12).dp),
                    )
                    if (showDone) {
                        archived.forEach { wish ->
                            Row(
                                Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).clickable(role = Role.Button) { onOpen(wish) }
                                    .heightIn(min = 56.dp).padding(horizontal = Spacing.m, vertical = Spacing.s).testTag(wishTag(wish.id)),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.m),
                            ) {
                                WishThumb(session, wish.photos, size = 40.dp)
                                Column(Modifier.weight(1f)) {
                                    Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.titleMedium, color = colors.inkMuted)
                                    Text(
                                        wish.done?.let { "Получено ${Dates.dayMonth(it)}" } ?: "Подарено",
                                        style = SemsovetTheme.type.bodySmall,
                                        color = colors.inkMuted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            if (canEdit) {
                MainButton(
                    "Желание",
                    onClick = { sheets.show { WishSheet(session, member.id, wishes, null, child, categories) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}

/** Бюджет ближайшего повода (02-gifts п. 2.4): тайный, в области `gift:<человек>`; пусто — снять. */
@Composable
private fun ColumnScope.BudgetSheet(session: Session, member: MemberInfo, occasion: Upcoming, budget: Long?) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var text by remember { mutableStateOf(budget?.toString().orEmpty()) }
    val amount = text.filter(Char::isDigit).toLongOrNull()?.takeIf { it > 0 }
    Text("Бюджет ${ImportantDates.onText(occasion.date)}", style = SemsovetTheme.type.titleLarge, color = SemsovetTheme.colors.ink)
    Text("${member.name} его не увидит. Сколько семья готова потратить — ориентир для всех, кто дарит.", style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted)
    fun save() {
        scope.launch {
            session.gifts.apply(member.id, listOf(GiftSecrets.budget(occasion.date.id, amount)))
            sheets.hide()
        }
    }
    TextInput(
        "До, ₽", text, { text = it.filter(Char::isDigit).take(9) }, placeholder = "15 000",
        helper = "Пусто — без бюджета", tag = BUDGET_FIELD_TAG, words = false, onDone = ::save,
    )
    MainButton(if (amount == null && budget != null) "Снять бюджет" else "Сохранить", onClick = ::save, modifier = Modifier.fillMaxWidth())
}

/**
 * Над чужим списком (02-gifts п. 2.1, шаг 2.5): порядок — «По порядку», «По голосам», «Дешевле», «Дороже»;
 * категории — только встречающиеся в списке; цена — если она есть хоть у одного желания. Повторное нажатие
 * на выбранную категорию снимает её.
 */
@Composable
private fun Filters(wishes: List<Wish>, family: List<String>, filter: WishFilter, onFilter: (WishFilter) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            WishSort.entries.forEach { sort ->
                Chip(sort.label, selected = filter.sort == sort, onClick = { onFilter(filter.copy(sort = sort)) }, modifier = Modifier.testTag(sortTag(sort)))
            }
        }
        val shownCategories = WishFilters.shownCategories(wishes, family)
        val prices = WishFilters.hasPrices(wishes)
        if (shownCategories.size > 1 || prices) {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                if (shownCategories.size > 1) {
                    shownCategories.forEach { name ->
                        Chip(name, selected = filter.category == name, onClick = {
                            onFilter(filter.copy(category = if (filter.category == name) null else name))
                        })
                    }
                }
                if (prices) {
                    PriceLimit.entries.filter { it != PriceLimit.ANY }.forEach { limit ->
                        Chip(limit.label, selected = filter.price == limit, onClick = {
                            onFilter(filter.copy(price = if (filter.price == limit) PriceLimit.ANY else limit))
                        })
                    }
                }
            }
        }
    }
}

fun sortTag(sort: WishSort) = "sort-${sort.name}"

/** «Новое» — желание ребёнка из одного фото: название допишут взрослые. */
@Composable
private fun NewMark() {
    val colors = SemsovetTheme.colors
    Box(Modifier.clip(RoundedCornerShape(50)).background(colors.blush).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text("Новое", style = SemsovetTheme.type.labelLarge, color = colors.kumachText)
    }
}

/**
 * Карточка чужого желания (02-gifts п. 2.1): фото листаются (нажатие — во весь экран), название, номер в
 * списке, цена, категория, заметка владельца, ссылки — в браузере или приложении магазина. Список ребёнка и
 * профиля без телефона взрослые правят здесь же («Изменить»). Ниже — «Тайное» (шаг 2.4): голоса, бронь, общий
 * подарок, «куплено», комментарии.
 */
@Composable
fun WishCardScreen(
    session: Session,
    member: MemberInfo,
    wishes: List<Wish>,
    wishId: String,
    canEdit: Boolean,
    records: List<SecretRecord>,
    people: GiftPeople,
    clock: () -> Long,
    zone: TimeZone,
    onBack: (() -> Unit)?,
    scroll: ScrollState,
) {
    val colors = SemsovetTheme.colors
    val index = wishes.indexOfFirst { it.id == wishId }
    val wish = wishes.getOrNull(index)
    var viewing: Int? by remember { mutableStateOf(null) }
    Column(Modifier.fillMaxSize().testTag(WISH_CARD_TAG)) {
        BackTopBar(wish?.let(Wishes::shownTitle) ?: member.name, onBack)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = Spacing.xxl),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            if (wish == null) {
                Text("Этого желания уже нет в списке.", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
            } else {
                WishDetails(session, member, wishes, wish, index, canEdit, onView = { viewing = it })
                SecretBlock(session, member.id, member.name, wish, records, people, clock, zone)
            }
        }
    }
    val shown = viewing
    if (wish != null && shown != null) PhotoViewer(session, wish.photos, shown, onClose = { viewing = null })
}

@Composable
private fun WishDetails(session: Session, member: MemberInfo, wishes: List<Wish>, wish: Wish, index: Int, canEdit: Boolean, onView: (Int) -> Unit) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val links = LocalUriHandler.current
    val categories = LocalWishCategories.current
    if (wish.photos.isNotEmpty()) {
        val pager = rememberPagerState { wish.photos.size }
        Box {
            HorizontalPager(pager, Modifier.fillMaxWidth().height(280.dp).clip(Corners.card).background(colors.tile)) { page ->
                PhotoImage(
                    session, wish.photos[page].full,
                    Modifier.fillMaxSize().clickable(role = Role.Image, onClickLabel = "Во весь экран") { onView(page) },
                    description = "Фото ${page + 1} из ${wish.photos.size}",
                    crop = false,
                )
            }
            if (wish.photos.size > 1) {
                Text(
                    "${pager.currentPage + 1} из ${wish.photos.size}",
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.s).clip(RoundedCornerShape(50))
                        .background(colors.paper).padding(horizontal = 10.dp, vertical = 4.dp),
                    style = SemsovetTheme.type.bodySmall,
                    color = colors.ink,
                )
            }
        }
    }
    Column(Modifier.padding(horizontal = Spacing.xs), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Text(Wishes.shownTitle(wish), modifier = Modifier.weight(1f, fill = false), style = SemsovetTheme.type.titleLarge, color = colors.ink)
            if (Wishes.isNew(wish)) NewMark()
        }
        Text(
            listOfNotNull("№${index + 1} в списке", wish.price?.let(Wishes::priceText), wish.category).joinToString(" · "),
            style = SemsovetTheme.type.bodyMedium,
            color = colors.inkMuted,
        )
        wish.note?.let { Text(it, style = SemsovetTheme.type.bodyLarge, color = colors.ink) }
    }
    if (wish.links.isNotEmpty()) {
        Group {
            wish.links.forEachIndexed { i, link ->
                ListRow(
                    link.substringAfter("://").substringBefore('/').removePrefix("www."),
                    "Открыть в браузере или приложении магазина",
                    leading = { RowIcon(Icons.Link) },
                    modifier = Modifier.testTag(linkTag(i)),
                    onClick = { runCatching { links.openUri(Wishes.url(link)) } },
                )
            }
        }
    }
    if (canEdit) {
        TextAction("Изменить", onClick = {
            sheets.show { WishSheet(session, member.id, wishes, wish, child = member.role == FamilyRole.CHILD, categories = categories) }
        }, modifier = Modifier.offset(x = (-12).dp))
    }
}

