package com.akenory.semsovet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.ui.components.BackHandlerFn
import com.akenory.semsovet.ui.components.IncomingLinks
import com.akenory.semsovet.ui.components.IncomingShares
import com.akenory.semsovet.ui.components.IncomingTabs
import com.akenory.semsovet.ui.components.LocalLinks
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalShares
import com.akenory.semsovet.ui.components.NoBack
import com.akenory.semsovet.ui.components.NoPhoneActions
import com.akenory.semsovet.ui.components.PhoneActions
import com.akenory.semsovet.ui.components.SheetHost
import com.akenory.semsovet.ui.family.LinkOpener
import com.akenory.semsovet.ui.family.NewFamilyScreen
import com.akenory.semsovet.ui.gifts.GiftReminderPlanner
import com.akenory.semsovet.ui.gifts.GiftRoutes
import com.akenory.semsovet.ui.gifts.GiftsTab
import com.akenory.semsovet.ui.gifts.ShareOpener
import com.akenory.semsovet.ui.login.LoginFlow
import com.akenory.semsovet.ui.login.UpdateScreen
import com.akenory.semsovet.ui.menu.MenuRoutes
import com.akenory.semsovet.ui.menu.MenuTab
import com.akenory.semsovet.ui.more.MoreRoutes
import com.akenory.semsovet.ui.more.MoreTab
import com.akenory.semsovet.ui.shell.AppShell
import com.akenory.semsovet.ui.shell.TabIcons
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.shop.ShopRoutes
import com.akenory.semsovet.ui.shop.ShopTab
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlin.time.Clock
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

/**
 * Всё приложение — один экран Compose: его показывают MainActivity на Android и iosApp на iPhone.
 * Тема — как у телефона: светлая или тёмная. Без входа — экраны входа, со входом — вкладки, со старой
 * версией — «Обновите Семсовет» (шаг 1.7а).
 *
 * @param session вход на этом телефоне: платформа создаёт её один раз (`androidSession`, `iosSession`).
 * @param platform чья сборка: «Обновите» подсказывает, где взять новую.
 * @param backHandler системная «Назад» (на Android — `BackHandler`): с экрана кода — к почте, из «Мои телефоны» —
 *   в «Ещё», с вкладки, отличной от Главной, — на Главную; с Главной приложение закрывается.
 * @param clock часы телефона, миллисекунды UTC; [zone] — его пояс. Тесты подставляют свои.
 * @param phone «Поделиться», «Скопировать» и камера платформы.
 * @param links ссылки, открытые в приложении (`semsovet://`) или отсканированные.
 * @param shares то, чем поделились из других приложений.
 */
@Composable
fun SemsovetApp(
    session: Session,
    darkTheme: Boolean = isSystemInDarkTheme(),
    platform: Platform = Platform.ANDROID,
    backHandler: BackHandlerFn = NoBack,
    clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    zone: TimeZone = TimeZone.currentSystemDefault(),
    phone: PhoneActions = NoPhoneActions(),
    links: IncomingLinks = IncomingLinks.shared,
    shares: IncomingShares = IncomingShares.shared,
) {
    SemsovetTheme(darkTheme) {
        CompositionLocalProvider(LocalPhone provides phone, LocalLinks provides links, LocalShares provides shares) {
        SheetHost(backHandler) { back ->
            // Отсканированный QR-код или ссылка semsovet:// — при любом экране (шаг 1.8б).
            LinkOpener(session)
            // «Поделиться → Семсовет» из магазина или галереи — шторка «В мой список» (шаг 2.8).
            ShareOpener(session)
            val state by session.state.collectAsState()
            // При запуске: действует ли вход (вдруг с другого телефона из «Мои телефоны» вышли) и свежий профиль.
            LaunchedEffect(session) { session.refresh() }
            when (val s = state) {
                SessionState.SignedOut -> LoginFlow(session, back, clock)
                is SessionState.SignedIn -> SignedInApp(session, s.account, back, clock, zone)
                is SessionState.UpdateRequired -> UpdateScreen(s.message, platform, session)
            }
        }
        }
    }
}

/**
 * Вошедший: семьи нет — «Новая семья» (шаг 1.8а), иначе вкладки. Пока семья неизвестна (только что вошли,
 * ответа ещё нет) — пустой экран; без связи — вкладки: человек работает со своими данными.
 * Выбранная вкладка и открытое в «Ещё» — над веткой «широкий / узкий» в оболочке.
 */
@Composable
private fun SignedInApp(session: Session, account: Account, backHandler: BackHandlerFn, clock: () -> Long, zone: TimeZone) {
    // Хранится имя: так оно переживает и пересоздание окна, и выгрузку из памяти.
    var saved by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    var moreRoute by rememberSaveable { mutableStateOf("") }
    var giftsRoute by rememberSaveable { mutableStateOf("") }
    var shopRoute by rememberSaveable { mutableStateOf("") }
    var menuRoute by rememberSaveable { mutableStateOf("") }
    val familyState by session.family.state.collectAsState()
    var checked by remember(account.personId) { mutableStateOf(false) }
    LaunchedEffect(account.personId) {
        session.family.refresh()
        checked = true
    }
    val current = familyState
    if (current != null && current.family == null) {
        LaunchedEffect(Unit) {
            saved = Tab.HOME.name
            moreRoute = ""
            giftsRoute = ""
            shopRoute = ""
            menuRoute = ""
        }
        NewFamilyScreen(session, account, current.notice)
        return
    }
    if (current == null && !checked) {
        Box(Modifier.fillMaxSize().background(SemsovetTheme.colors.paper))
        return
    }
    // Родственнику — только «Подарки» и «Ещё» (шаг 2.9); «домашняя» вкладка — первая из его вкладок.
    val tabs = Layout.tabs(current?.family?.members?.firstOrNull { it.id == account.personId }?.role)
    val home = tabs.first()
    val tab = Tab.fromSaved(saved).takeIf { it in tabs } ?: home
    val inMore = tab == Tab.MORE && moreRoute.isNotEmpty()
    val inGifts = tab == Tab.GIFTS && giftsRoute.isNotEmpty()
    val inShop = tab == Tab.SHOP && ShopRoutes.isOpen(shopRoute)
    val inMenu = tab == Tab.MENU && MenuRoutes.isOpen(menuRoute)
    // Напоминания о поводах за 14 дней (шаг 2.9) — телефон ставит сам, при каждом открытии.
    GiftReminderPlanner(session, account, clock, zone)
    backHandler(inMore || inGifts || inShop || inMenu || tab != home) {
        when {
            inMore -> moreRoute = MoreRoutes.up(moreRoute)
            inGifts -> giftsRoute = GiftRoutes.up(giftsRoute)
            inShop -> shopRoute = ShopRoutes.up(shopRoute)
            inMenu -> menuRoute = MenuRoutes.up(menuRoute)
            else -> saved = home.name
        }
    }
    // Число на «Покупках» (шаг 3.4): сколько нужно купить во всех видимых списках.
    val listIds = current?.family?.shopLists?.map { it.id }.orEmpty().ifEmpty { listOf(ShopLists.PRODUCTS) }
    val shopFlow = remember(account.personId, current?.family?.id, listIds) {
        session.shop.itemsOf(listIds).map { lists -> lists.values.sumOf { ShopItems.needCount(it) } }
    }
    val toBuy by shopFlow.collectAsState(0)
    // Позвали снаружи — виджет «Продукты» открывает «Покупки».
    val incoming by IncomingTabs.shared.tab.collectAsState()
    LaunchedEffect(incoming) {
        val wanted = incoming ?: return@LaunchedEffect
        if (wanted in tabs) saved = wanted.name
        IncomingTabs.shared.take()
    }
    AppShell(selected = tab, onSelect = { saved = it.name }, tabs = tabs, badges = if (Tab.SHOP in tabs) mapOf(Tab.SHOP to toBuy) else emptyMap()) { shown ->
        when (shown) {
            Tab.MORE -> MoreTab(session, account, moreRoute, onRoute = { moreRoute = it }, clock = clock, zone = zone)
            Tab.GIFTS -> GiftsTab(session, account, giftsRoute, onRoute = { giftsRoute = it }, clock = clock, zone = zone)
            Tab.SHOP -> ShopTab(session, account, shopRoute, onRoute = { shopRoute = it }, clock = clock)
            Tab.MENU -> MenuTab(session, account, menuRoute, onRoute = { menuRoute = it }, clock = clock, zone = zone)
            else -> EmptyTab(shown)
        }
    }
}

/** Вкладка, раздела которой ещё нет (шаг 1.1): заголовок и пара слов, что здесь будет. */
@Composable
private fun EmptyTab(tab: Tab) {
    val colors = SemsovetTheme.colors
    val (title, text) = when (tab) {
        Tab.HOME -> "Здесь будет «Сегодня»" to "Ближайшие праздники, что купить и что на ужин"
        Tab.SHOP -> "Здесь будут покупки" to "Общие списки: кто купил — у всех отметилось"
        Tab.GIFTS -> "Здесь будут подарки" to "Списки желаний и тайные голоса"
        Tab.MENU -> "Здесь будет меню" to "Что готовим на неделю и хотелки"
        Tab.MORE -> "Здесь будет остальное" to "Документы, семья, даты и настройки"
    }
    TwoPane(
        list = {
            Column(Modifier.fillMaxSize()) {
                TopBar(tab.title)
                Column(
                    modifier = Modifier.weight(1f).fillMaxSize().padding(Spacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier.size(Sizes.iconTile).background(colors.blush, Corners.iconTile),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TabIcons.of(tab), contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(26.dp))
                    }
                    Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
                    Text(
                        text = text,
                        modifier = Modifier.widthIn(max = 320.dp),
                        style = SemsovetTheme.type.bodyMedium,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
        detail = {
            Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                Text(
                    text = "Здесь откроется карточка: желание, рецепт, документ",
                    modifier = Modifier.widthIn(max = 320.dp),
                    style = SemsovetTheme.type.bodyMedium,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
