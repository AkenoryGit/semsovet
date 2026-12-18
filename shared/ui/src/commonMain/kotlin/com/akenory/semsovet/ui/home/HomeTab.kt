package com.akenory.semsovet.ui.home

import com.akenory.semsovet.ui.components.Art
import com.akenory.semsovet.ui.components.Illustration
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.garage.VehicleArt
import com.akenory.semsovet.ui.garage.displayName
import com.akenory.semsovet.data.account.Outcome
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.home.Today
import com.akenory.semsovet.core.home.TodayCard
import com.akenory.semsovet.core.home.TodayInput
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.menu.MenuDays
import com.akenory.semsovet.core.shop.ShopListRecords
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopTrips
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Card
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.IconTile
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import androidx.compose.ui.text.style.TextAlign
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.gifts.GiftRoutes
import com.akenory.semsovet.ui.menu.MenuRoutes
import com.akenory.semsovet.ui.more.MoreRoutes
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

const val HOME_SHOP_TAG = "home-shop"
const val HOME_OCCASION_TAG = "home-occasion"
const val HOME_MENU_TAG = "home-menu"
const val HOME_FRESH_TAG = "home-fresh"
const val HOME_QUIET_TAG = "home-quiet"
const val HOME_GO_TAG = "home-go"

/**
 * Главная «Сегодня» (06-home п. 6.1, шаг 6.1): ближайший повод, что купить, что на ужин и новые хотелки — только
 * то, что есть. Разделов, которых у человека нет (родственнику — покупки и меню), Главная не читает. Красной
 * главной кнопки нет: у карточек свои действия. [onOpen] — перейти во вкладку на нужный экран.
 */
@Composable
fun HomeTab(session: Session, account: Account, clock: () -> Long, zone: TimeZone, onOpen: (Tab, String) -> Unit) {
    val familyState by session.family.state.collectAsState()
    val members = familyState?.family?.members.orEmpty()
    val me = members.firstOrNull { it.id == account.personId }
    val tabs = Layout.tabs(me?.role)
    val familyKey = account.personId to familyState?.family?.id
    val people = members.filter { !it.left }.associate { it.id to it.name }
    val others = people.keys.filter { it != account.personId }
    val shopOn = Tab.SHOP in tabs
    val menuOn = Tab.MENU in tabs

    val profilesFlow = remember(familyKey) { session.family.profiles() }
    val profiles by profilesFlow.collectAsState(emptyMap())
    val ownDatesFlow = remember(familyKey) { session.family.ownDates() }
    val ownDates by ownDatesFlow.collectAsState(emptyList())
    val settingsFlow = remember(familyKey) { session.family.settings() }
    val settings by settingsFlow.collectAsState(emptyMap())
    val wishesFlow = remember(familyKey, others) { session.gifts.wishesOf(others) }
    val wishes by wishesFlow.collectAsState(emptyMap())
    val secretsFlow = remember(familyKey, others) { session.gifts.secretsOf(others) }
    val secrets by secretsFlow.collectAsState(emptyMap())
    val productsFlow = remember(familyKey, shopOn) { if (shopOn) session.shop.items(ShopLists.PRODUCTS) else flowOf(emptyList()) }
    val products by productsFlow.collectAsState(emptyList())
    val metaFlow = remember(familyKey, shopOn) { if (shopOn) session.shop.lists(listOf(ShopLists.PRODUCTS)) else flowOf(emptyMap()) }
    val metas by metaFlow.collectAsState(emptyMap())
    val wantsFlow = remember(familyKey, menuOn) { if (menuOn) session.menu.wants() else flowOf(emptyList()) }
    val wants by wantsFlow.collectAsState(emptyList())
    val daysFlow = remember(familyKey, menuOn) { if (menuOn) session.menu.days() else flowOf(emptyList()) }
    val days by daysFlow.collectAsState(emptyList())

    val now = clock()
    val today = Dates.day(now, zone)
    val dates = ImportantDates.all(people, profiles, settings, ownDates, today)
    val cards = Today.cards(
        TodayInput(
            me = account.personId,
            people = people,
            dates = dates,
            today = today,
            now = now,
            products = products,
            wants = wants,
            menuDays = days,
            wishes = wishes,
            secrets = secrets.mapValues { (_, records) -> GiftSecrets.parse(records) },
        ),
    )
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val meta = metas[ShopLists.PRODUCTS] ?: ShopListRecords.parse(ShopLists.PRODUCTS, null)

    Column(Modifier.fillMaxSize().testTag("preview-home")) {
        Column(
            Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.s, bottom = Spacing.xxl),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                val hour = kotlin.time.Instant.fromEpochMilliseconds(now).toLocalDateTime(zone).hour
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                    Column(Modifier.weight(1f).padding(top = Spacing.m, bottom = Spacing.xs), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(Dates.short(today), style = SemsovetTheme.type.bodyLarge, color = SemsovetTheme.colors.inkMuted)
                        Text(Today.greeting(hour, me?.name), style = SemsovetTheme.type.headlineMedium, color = SemsovetTheme.colors.ink, modifier = Modifier.semantics { heading() })
                    }
                    Illustration(Art.HOUSE, Modifier.size(82.dp))
                }
                familyState?.family?.let { family ->
                    key(familyKey, family.version) {
                        var target by remember { mutableStateOf<Pair<String, String>?>(null) }
                        var vehicles by remember { mutableStateOf(emptyList<Car>()) }
                        LaunchedEffect(target, today) {
                            while (target == null) {
                                vehicles = (session.garage() as? Outcome.Ok)?.value?.cars.orEmpty()
                                kotlinx.coroutines.delay(60_000)
                            }
                        }
                        val alerts = vehicles.flatMap { car -> car.alerts(today.toString()).map { car to it } }
                            .sortedWith(compareBy({ it.second.priority }, { it.second.due ?: "9999" }))
                        alerts.forEach { (car, task) ->
                            HomeCard(car.displayName, task.title, task.due ?: task.atKm?.let { "$it км" } ?: task.priority.label,
                                "garage-" + task.id, vehicle = car) {
                                target = car.id to task.id
                            }
                        }
                        target?.let {
                            com.akenory.semsovet.ui.garage.GarageCard(session, family, account.personId, today.toString(), it) {
                                vehicles = emptyList()
                                target = null
                            }
                        }
                        if (cards.isEmpty() && alerts.isEmpty()) Quiet(tabs, onOpen)
                    }
                }
                cards.sortedBy {
                    when (it) {
                        is TodayCard.Occasion -> if (it.whenText.endsWith("сегодня", true)) 0 else 3
                        is TodayCard.Menu -> if (hour < 19) 1 else 2
                        is TodayCard.Shop -> if (hour < 19) 2 else 1
                        is TodayCard.Fresh -> 4
                    }
                }.forEach { card ->
                    when (card) {
                        is TodayCard.Occasion -> HomeCard(
                            card.title,
                            card.whenText,
                            card.leader?.let { "Лидер: «$it» · ${Today.votesText(card.votes)}" } ?: "Пока никто не голосовал",
                            HOME_OCCASION_TAG, Art.GIFT,
                        ) { onOpen(Tab.GIFTS, card.personId?.let { GiftRoutes.person(it) } ?: "") }
                        is TodayCard.Shop -> HomeCard(
                            "Продукты — ${card.count}",
                            card.first.joinToString(", ") + if (card.count > card.first.size) " и ещё ${card.count - card.first.size}" else "",
                            null,
                            HOME_SHOP_TAG, Art.SHOP,
                            action = if (ShopTrips.canGo(meta, account.personId, now)) "Иду в магазин" else null,
                            onAction = { scope.launch { session.shop.goShopping(ShopLists.PRODUCTS, account.personId, clock()) } },
                        ) { onOpen(Tab.SHOP, "") }
                        is TodayCard.Menu -> HomeCard(
                            "${card.meal.title} · ${card.dish}",
                            card.wantOf?.let { "хотелка: $it" } ?: MenuDays.onDay(today, today),
                            null,
                            HOME_MENU_TAG, Art.MEAL,
                        ) { onOpen(Tab.MENU, MenuRoutes.WEEK) }
                        is TodayCard.Fresh -> HomeCard("Новые хотелки", card.lines.joinToString("\n"), null, HOME_FRESH_TAG, Art.FAMILY) { onOpen(Tab.MENU, MenuRoutes.WANTS) }
                    }
                }
            }
        }
    }
}

/** Карточка Главной: заголовок, подпись, до одного своего действия; нажатие по карточке открывает раздел. */
@Composable
private fun HomeCard(title: String, text: String, extra: String?, tag: String, art: Art = Art.GARAGE, vehicle: Car? = null, action: String? = null, onAction: () -> Unit = {}, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Card(Modifier.clip(Corners.card).clickable(role = Role.Button, onClick = onClick).testTag(tag)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
            if (vehicle != null) VehicleArt(vehicle, Modifier.size(80.dp, 64.dp))
            else Illustration(art, Modifier.size(64.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink)
                if (text.isNotEmpty()) Text(text, style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted)
                if (extra != null) Text(extra, style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.kumachText)
                if (action != null) {
                    Row(Modifier.fillMaxWidth()) { TextAction(action, onClick = onAction, modifier = Modifier.testTag(HOME_GO_TAG)) }
                }
            }
        }
    }
}

/** «Пока тихо»: новая семья — три первых шага вместо карточек (06-home п. 6.1, макет Главной). */
@Composable
private fun Quiet(tabs: List<Tab>, onOpen: (Tab, String) -> Unit) {
    val colors = SemsovetTheme.colors
    Column(
        Modifier.fillMaxWidth().padding(vertical = Spacing.xl).testTag(HOME_QUIET_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        IconTile(com.akenory.semsovet.ui.shell.TabIcons.Home, size = 72.dp)
        Text("Пока тихо", style = SemsovetTheme.type.titleLarge, color = colors.ink)
        Text(
            "Здесь будет главное на сегодня: что купить, ближайший праздник и что на ужин.",
            style = SemsovetTheme.type.bodyLarge,
            color = colors.inkMuted,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 340.dp),
        )
    }
    SectionTitle("С чего начать")
    Group {
        ListRow("Пригласить семью", "Ссылкой или QR-кодом", { RowIcon(Icons.UserPlus) }, onClick = { onOpen(Tab.MORE, MoreRoutes.FAMILY) })
        if (Tab.GIFTS in tabs) ListRow("Добавить своё желание", "Чтобы знали, что подарить", { RowIcon(Icons.Gift) }, onClick = { onOpen(Tab.GIFTS, GiftRoutes.MY) })
        if (Tab.SHOP in tabs) ListRow("Записать, что купить", "Список увидят все взрослые", { RowIcon(Icons.Bag) }, onClick = { onOpen(Tab.SHOP, "") })
    }
}
