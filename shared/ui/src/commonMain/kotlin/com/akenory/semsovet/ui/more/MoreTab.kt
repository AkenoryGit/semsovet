package com.akenory.semsovet.ui.more

import androidx.compose.foundation.layout.*
import androidx.compose.material3.ElevatedCard
import com.akenory.semsovet.ui.components.Art
import com.akenory.semsovet.ui.components.Illustration
import androidx.compose.foundation.layout.size
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.ui.family.SwitchMark
import com.akenory.semsovet.core.gifts.GiftReminders
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.FamilyTexts
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Banner
import com.akenory.semsovet.ui.components.ConfirmSheet
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.family.ChildLoginHolder
import com.akenory.semsovet.ui.family.ChildLoginScreen
import com.akenory.semsovet.ui.family.DATES
import com.akenory.semsovet.ui.family.DEVICES
import com.akenory.semsovet.ui.family.DatesData
import com.akenory.semsovet.ui.family.DatesScreen
import com.akenory.semsovet.ui.family.FamilyCalls
import com.akenory.semsovet.ui.family.FamilyScreen
import com.akenory.semsovet.ui.family.FamilySettingsScreen
import com.akenory.semsovet.ui.family.LOGIN
import com.akenory.semsovet.ui.family.MEMBER
import com.akenory.semsovet.ui.family.MemberScreen
import com.akenory.semsovet.ui.family.SETTINGS
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.shell.TabIcons
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.datetime.TimeZone

const val FAMILY_ROW_TAG = "more-family"
const val REMINDERS_ROW_TAG = "more-reminders"
const val NOTICE_SHOP_ROW_TAG = "more-notice-shop"
const val NOTICE_GIFTS_ROW_TAG = "more-notice-gifts"
const val NOTICE_MENU_ROW_TAG = "more-notice-menu"

/**
 * Что открыто в «Ещё» — строкой, чтобы пережить и сложение Fold, и выгрузку из памяти: "" — список,
 * «family» — «Семья», «family/devices», «family/dates», «family/settings», «family/member/<id>», «family/login/<id>».
 */
object MoreRoutes {
    const val FAMILY = "family"

    /** «Назад»: из «Входа» — к человеку, из экрана внутри «Семьи» — в «Семью», из «Семьи» — в список. */
    fun up(route: String): String = when {
        route.startsWith("$FAMILY/login/") -> "$FAMILY/member/" + route.removePrefix("$FAMILY/login/")
        route.contains('/') -> FAMILY
        else -> ""
    }

    /** Экран внутри «Семьи»: «devices», «dates», «settings», «member/<id>» или "". */
    fun sub(route: String): String = route.substringAfter("$FAMILY/", "")
}

/**
 * Вкладка «Ещё»: кто вошёл, «Семья» (шаг 1.8а) и в ней — «Мои телефоны», люди, настройки. На сложенном
 * Fold и iPhone экраны открываются стопкой, на разложенном — «Семья» слева, открытое — справа.
 *
 * @param route что открыто ([MoreRoutes]) — хранится в приложении, над веткой «широкий / узкий», как и
 *   прокрутка «Семьи» и список телефонов: сложение Fold ничего не сбрасывает.
 */
@Composable
fun MoreTab(
    session: Session,
    account: Account,
    route: String,
    navigate: (Tab) -> Unit,
    bar: List<Tab>, change: (String?) -> Unit,
    onRoute: (String) -> Unit,
    clock: () -> Long,
    zone: TimeZone,
) {
    val scope = rememberCoroutineScope()
    val devices = remember(session) { DevicesHolder(session, scope) }
    val childLogin = remember(session) { ChildLoginHolder(session, scope) }
    val familyScroll = rememberScrollState()
    val state by session.family.state.collectAsState()
    val sub = MoreRoutes.sub(route)
    val inFamily = route.startsWith(MoreRoutes.FAMILY)
    LaunchedEffect(sub == DEVICES) { if (sub == DEVICES) devices.load() }
    LaunchedEffect(inFamily) { if (inFamily) session.family.refresh() }
    val wide = LocalWide.current
    // Профили — над веткой «широкий / узкий»: сложение Fold не перечитывает их заново.
    val familyKey = account.personId to state?.family?.id
    val profilesFlow = remember(familyKey) { session.family.profiles() }
    val profiles by profilesFlow.collectAsState(emptyMap())
    val ownDatesFlow = remember(familyKey) { session.family.ownDates() }
    val ownDates by ownDatesFlow.collectAsState(emptyList())
    val settingsFlow = remember(familyKey) { session.family.settings() }
    val settings by settingsFlow.collectAsState(emptyMap())
    val today = Dates.day(clock(), zone)

    @Composable
    fun Opened(onBack: (() -> Unit)?) {
        when {
            sub == DEVICES -> DevicesScreen(devices, onBack, clock = clock, zone = zone)
            sub == SETTINGS -> FamilySettingsScreen(session, account, state, settings, onBack)
            sub == DATES -> DatesScreen(session, account, state, DatesData(profiles, ownDates, settings), today, onBack)
            sub.startsWith(MEMBER) -> MemberScreen(
                session,
                account,
                state,
                sub.removePrefix(MEMBER),
                onBack,
                onOpen = { onRoute("${MoreRoutes.FAMILY}/$it") },
                zone = zone,
                profile = profiles[sub.removePrefix(MEMBER)] ?: Profile(),
                today = today,
            )
            sub.startsWith(LOGIN) -> ChildLoginScreen(childLogin, state, sub.removePrefix(LOGIN), onBack, clock)
        }
    }

    TwoPane(
        list = {
            when {
                sub.isNotEmpty() && !wide -> Opened(onBack = { onRoute(MoreRoutes.up(route)) })
                inFamily -> FamilyScreen(
                    session,
                    account,
                    state,
                    selected = if (wide) sub else null,
                    onOpen = { onRoute("${MoreRoutes.FAMILY}/$it") },
                    onBack = { onRoute("") },
                    scroll = familyScroll,
                    zone = zone,
                )
                else -> MoreMenu(session, account, navigate = navigate, bar = bar, change = change, onDates = { onRoute("${MoreRoutes.FAMILY}/$DATES") }, onFamily = { onRoute(MoreRoutes.FAMILY) }, zone = zone)
            }
        },
        detail = {
            if (sub.isNotEmpty()) {
                // Справа «Назад» есть только у «Входа»: он открывается из карточки человека.
                Opened(onBack = if (sub.startsWith(LOGIN)) ({ onRoute(MoreRoutes.up(route)) }) else null)
            } else {
                Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                    Text(
                        if (inFamily) "Выберите человека слева" else "Выберите слева, что открыть",
                        modifier = Modifier.widthIn(max = 320.dp),
                        style = SemsovetTheme.type.bodyMedium,
                        color = SemsovetTheme.colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    )
}

/** Список «Ещё»: кто вошёл, «Семья», «Удалить аккаунт». Документы, даты и настройки придут со своими шагами. */
@Composable
private fun MoreMenu(session: Session, account: Account, navigate: (Tab) -> Unit, bar: List<Tab>, change: (String?) -> Unit, onDates: () -> Unit, onFamily: () -> Unit, zone: TimeZone) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val calls = remember { FamilyCalls(scope) }
    val state by session.family.state.collectAsState()
    Column(Modifier.fillMaxSize().testTag("preview-more")) {
        TopBar("Ещё")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            account.deleteAt?.let { at ->
                Banner(FamilyTexts.accountDeletes(at, zone), action = "Отменить", onAction = { calls.run({ session.family.restoreAccount() }) })
            }
            calls.error?.let { Text(it, style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.kumachText) }
            val email = account.email
            val title = account.name.ifBlank { email ?: "Вы вошли" }
            val subtitle = if (account.name.isNotBlank()) email else "Вы вошли по этой почте"
            val permitted = Layout.tabs(state?.family?.members?.find { it.id == account.personId }?.role)
            val sections = listOfNotNull(
                Triple("Семья", Art.FAMILY, null),
                Triple("Гараж", Art.GARAGE, Tab.GARAGE),
                Triple("Даты", Art.DATE, Tab.MORE),
                Triple("Подарки", Art.GIFT, Tab.GIFTS),
                Triple("Покупки", Art.SHOP, Tab.SHOP).takeIf { Tab.SHOP in permitted },
                Triple("Меню", Art.MEAL, Tab.MENU).takeIf { Tab.MENU in permitted },
            )
            sections.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.height(IntrinsicSize.Min)) {
                    pair.forEach { (name, art, dest) ->
                        ElevatedCard(
                            onClick = { when (dest) { null -> onFamily(); Tab.MORE -> onDates(); else -> navigate(dest) } },
                            modifier = Modifier.weight(1f).fillMaxHeight().testTag(
                                if (dest == null) FAMILY_ROW_TAG else "more-" + dest.name.lowercase()),
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Illustration(art, Modifier.fillMaxWidth().height(80.dp))
                                Text(name, style = SemsovetTheme.type.titleMedium)
                            }
                        }
                    }
                }
            }
            Text("Настройки", color = SemsovetTheme.colors.ink, style = SemsovetTheme.type.titleMedium)
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides SemsovetTheme.colors.ink) {
                PersonalTabs(bar, permitted, change)
            }
            Group {
                ListRow(title, subtitle, leading = { RowIcon(Icons.User) })
                // Напоминания о поводах (шаг 2.9) — на этом телефоне.
                val reminders by session.reminders.collectAsState()
                ListRow(
                    "Напоминать о праздниках",
                    "За ${GiftReminders.DAYS_BEFORE} дней до дня рождения и праздника — пора решить подарок",
                    leading = { Illustration(Art.DATE, Modifier.size(44.dp)) },
                    modifier = Modifier.testTag(REMINDERS_ROW_TAG),
                    onClick = { session.setReminders(!reminders) },
                    trailing = { SwitchMark(reminders) },
                )
                // Уведомления о новом (шаг 1.9г) — на этом телефоне; у родственника «Покупок» нет — и строки нет.
                val role = state?.family?.members?.firstOrNull { it.id == account.personId }?.role
                if (Tab.SHOP in Layout.tabs(role)) {
                    val noticeShop by session.noticeShop.collectAsState()
                    ListRow(
                        "Уведомления о покупках",
                        "Что добавили в списки, кто идёт в магазин",
                        leading = { RowIcon(Icons.Bag) },
                        modifier = Modifier.testTag(NOTICE_SHOP_ROW_TAG),
                        onClick = { session.setNoticeShop(!noticeShop) },
                        trailing = { SwitchMark(noticeShop) },
                    )
                }
                val noticeGifts by session.noticeGifts.collectAsState()
                ListRow(
                    "Уведомления о подарках",
                    "Новые желания раз в день, кто что дарит",
                    leading = { RowIcon(Icons.Gift) },
                    modifier = Modifier.testTag(NOTICE_GIFTS_ROW_TAG),
                    onClick = { session.setNoticeGifts(!noticeGifts) },
                    trailing = { SwitchMark(noticeGifts) },
                )
                if (Tab.MENU in Layout.tabs(role)) {
                    val noticeMenu by session.noticeMenu.collectAsState()
                    ListRow(
                        "Уведомления о меню",
                        "Вашу хотелку поставили в меню",
                        leading = { RowIcon(TabIcons.Menu) },
                        modifier = Modifier.testTag(NOTICE_MENU_ROW_TAG),
                        onClick = { session.setNoticeMenu(!noticeMenu) },
                        trailing = { SwitchMark(noticeMenu) },
                    )
                }
            }
            if (account.deleteAt == null) {
                TextAction("Удалить аккаунт", onClick = {
                    sheets.show {
                        ConfirmSheet(
                            title = "Удалить аккаунт?",
                            text = "Через 7 дней сотрутся ваши желания, голоса и закрытые папки, телефоны выйдут. До этого удаление можно отменить здесь же.",
                            confirm = "Удалить аккаунт",
                        ) { calls.run({ session.family.deleteAccount() }) }
                    }
                }, modifier = Modifier.padding(top = Spacing.s).offset(x = (-12).dp))
            }
        }
    }
}
