package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.SecretRecord
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishFilter
import com.akenory.semsovet.core.gifts.WishFilters
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.sync.FamilyAccess
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Avatar
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.family.person
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.datetime.TimeZone

const val MY_LIST_TAG = "gifts-my"

fun personTag(id: String) = "gifts-person-$id"

/**
 * Что открыто в «Подарках» — строкой, над веткой «широкий / узкий»: "" — люди, «my» — «Мой список»,
 * «person/<id>» — чужой список, «wish/<человек>/<желание>» — карточка желания.
 */
object GiftRoutes {
    const val MY = "my"
    private const val PERSON = "person/"
    private const val WISH = "wish/"

    fun person(id: String) = PERSON + id

    fun wish(personId: String, wishId: String) = "$WISH$personId/$wishId"

    /** Чей список открыт (и в карточке желания — тоже). */
    fun personOf(route: String): String? = when {
        route.startsWith(PERSON) -> route.removePrefix(PERSON)
        route.startsWith(WISH) -> route.removePrefix(WISH).substringBefore('/')
        else -> null
    }

    fun wishOf(route: String): String? = if (route.startsWith(WISH)) route.substringAfterLast('/') else null

    /** «Назад»: из карточки — в список человека, из списка — к людям. */
    fun up(route: String): String = if (route.startsWith(WISH)) person(personOf(route)!!) else ""
}

/**
 * Вкладка «Подарки» (02-gifts п. 2.1): «Мой список» и люди семьи с ближайшим поводом и числом желаний; чужой
 * список и карточка желания (шаг 2.3). На сложенном Fold и iPhone открытое — поверх, на разложенном — справа.
 * Желания, даты и прокрутка хранятся здесь, над веткой по ширине: сложение Fold их не сбрасывает.
 */
@Composable
fun GiftsTab(session: Session, account: Account, route: String, onRoute: (String) -> Unit, clock: () -> Long, zone: TimeZone) {
    val familyState by session.family.state.collectAsState()
    val members = familyState?.family?.members.orEmpty()
    val me = members.firstOrNull { it.id == account.personId }
    val child = me?.role == Role.CHILD
    val people = members.filter { it.id != account.personId && !it.left }
    val familyKey = account.personId to familyState?.family?.id
    val mineFlow = remember(account.personId) { session.gifts.wishes(account.personId) }
    val mine by mineFlow.collectAsState(emptyList())
    val ids = people.map { it.id }
    val othersFlow = remember(familyKey, ids) { session.gifts.wishesOf(ids) }
    val others by othersFlow.collectAsState(emptyMap())
    // Тайное о подарках остальным; своё сервер сюда не присылает (шаг 2.4).
    val secretsFlow = remember(familyKey, ids) { session.gifts.secretsOf(ids) }
    val secrets by secretsFlow.collectAsState(emptyMap())
    val ideasFlow = remember(familyKey, ids) { session.gifts.ideasOf(ids) }
    val ideas by ideasFlow.collectAsState(emptyMap())
    val giftPeople = GiftPeople(account.personId, members.associate { it.id to it.name })
    val profilesFlow = remember(familyKey) { session.family.profiles() }
    val profiles by profilesFlow.collectAsState(emptyMap())
    val ownDatesFlow = remember(familyKey) { session.family.ownDates() }
    val ownDates by ownDatesFlow.collectAsState(emptyList())
    val settingsFlow = remember(familyKey) { session.family.settings() }
    val settings by settingsFlow.collectAsState(emptyMap())
    val today = Dates.day(clock(), zone)
    val categories = WishFilters.categories(settings)
    val dates = ImportantDates.all(members.filter { !it.left }.associate { it.id to it.name }, profiles, settings, ownDates, today)
    val access = FamilyAccess(members.map { it.person() })

    val myScroll = rememberScrollState()
    val personId = GiftRoutes.personOf(route)
    val wishId = GiftRoutes.wishOf(route)
    val personScroll = remember(personId) { ScrollState(0) }
    // Фильтр и сортировка — свои у каждого списка, над веткой по ширине (шаг 2.5).
    var filter by remember(personId) { mutableStateOf(WishFilter()) }
    val wishScroll = remember(route) { ScrollState(0) }
    val wide = LocalWide.current
    val myOpen = route == GiftRoutes.MY

    fun occasion(id: String) = ImportantDates.occasion(id, dates, today)?.let(ImportantDates::occasionText)

    @Composable
    fun Opened(onBack: (() -> Unit)?) {
        val member = people.firstOrNull { it.id == personId }
        when {
            myOpen -> MyListScreen(
                session, account.personId, mine, onBack = onBack, scroll = myScroll, child = child,
                received = ImportantDates.justPassed(account.personId, dates, today), today = today,
            )
            member != null -> {
                val wishes = others[member.id].orEmpty()
                val canEdit = access.canWrite(account.personId, Scope.wish(member.id))
                if (wishId != null) {
                    WishCardScreen(
                        session, member, wishes, ideas[member.id].orEmpty(), wishId, canEdit, secrets[member.id].orEmpty(), giftPeople, clock, zone,
                        onBack = { onRoute(GiftRoutes.person(member.id)) },
                        scroll = wishScroll,
                    )
                } else {
                    val records = secrets[member.id].orEmpty()
                    PersonListScreen(
                        session, member, wishes, ideas[member.id].orEmpty(),
                        occasion = ImportantDates.occasion(member.id, dates, today),
                        last = ImportantDates.lastOccasion(member.id, dates, today),
                        budgets = GiftSecrets.budgets(records),
                        canEdit = canEdit,
                        secrets = GiftSecrets.parse(records),
                        people = giftPeople,
                        zone = zone,
                        filter = filter,
                        onFilter = { filter = it },
                        onBack = onBack,
                        onOpen = { onRoute(GiftRoutes.wish(member.id, it.id)) },
                        scroll = personScroll,
                    )
                }
            }
            else -> Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                Text(
                    "Выберите слева, чей список открыть",
                    modifier = Modifier.widthIn(max = 320.dp),
                    style = SemsovetTheme.type.bodyMedium,
                    color = SemsovetTheme.colors.inkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }

    CompositionLocalProvider(LocalWishCategories provides categories) {
    TwoPane(
        list = {
            if (route.isNotEmpty() && !wide) {
                Opened(onBack = { onRoute(GiftRoutes.up(route)) })
            } else {
                GiftsOverview(
                    session, account.personId, mine, child, people, members.map { it.id }, others, secrets, ::occasion,
                    selected = if (wide) route else "",
                    showButton = !(wide && myOpen),
                    onRoute = onRoute,
                )
            }
        },
        detail = { Opened(onBack = null) },
    )
    }
}

/**
 * Люди семьи карточками; первая — «Мой список». У остальных — ближайший повод и число желаний. Главная кнопка —
 * «Желание» (в свой список).
 */
@Composable
private fun GiftsOverview(
    session: Session,
    personId: String,
    mine: List<Wish>,
    child: Boolean,
    people: List<MemberInfo>,
    order: List<String>,
    others: Map<String, List<Wish>>,
    secrets: Map<String, List<SecretRecord>>,
    occasion: (String) -> String?,
    selected: String,
    showButton: Boolean,
    onRoute: (String) -> Unit,
) {
    val sheets = LocalSheets.current
    val categories = LocalWishCategories.current
    val scroll: ScrollState = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Подарки")
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
            ) {
                Group {
                    ListRow(
                        "Мой список",
                        Wishes.active(mine).size.let { n -> if (n == 0) "Пока пусто — добавьте, что хочется" else "${Wishes.count(n)} · голоса и брони вам не видны" },
                        leading = { RowIcon(Icons.Gift) },
                        modifier = Modifier.testTag(MY_LIST_TAG),
                        selected = selected == GiftRoutes.MY,
                        onClick = { onRoute(GiftRoutes.MY) },
                    )
                }
                if (people.isNotEmpty()) {
                    Group {
                        people.forEach { member ->
                            val count = Wishes.active(others[member.id].orEmpty()).size
                            val soon = occasion(member.id)
                            // «Вы ещё не голосовали» — если повод есть, желания есть, а вашего голоса нет (02-gifts п. 2.1).
                            val notVoted = soon != null && count > 0 &&
                                !GiftSecrets.hasVoted(GiftSecrets.parse(secrets[member.id].orEmpty()), personId)
                            val line = listOfNotNull(soon, if (count == 0) "пока пусто" else Wishes.count(count)).joinToString(" · ")
                            ListRow(
                                member.name,
                                if (notVoted) "$line\nВы ещё не голосовали" else line,
                                // Цвет — по порядку вступления в семью, как в «Семье».
                                leading = { Avatar(member.name, order.indexOf(member.id)) },
                                modifier = Modifier.testTag(personTag(member.id)),
                                selected = GiftRoutes.personOf(selected) == member.id,
                                onClick = { onRoute(GiftRoutes.person(member.id)) },
                            )
                        }
                    }
                }
            }
            if (showButton) {
                MainButton(
                    "Желание",
                    onClick = { sheets.show { WishSheet(session, personId, mine, null, child, categories) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}
