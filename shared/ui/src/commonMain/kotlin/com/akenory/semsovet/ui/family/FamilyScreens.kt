package com.akenory.semsovet.ui.family

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.family.FamilyTexts
import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.family.Profiles
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.FamilyInfo
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.gifts.WishCategoriesSection
import com.akenory.semsovet.ui.components.Avatar
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Banner
import com.akenory.semsovet.ui.components.Card
import com.akenory.semsovet.ui.components.ConfirmSheet
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.IconTile
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.InfoSheet
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalLinks
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

const val DEVICES_ROW_TAG = "more-devices"
const val FAMILY_NAME_TAG = "family-name"
const val PERSON_NAME_TAG = "person-name"
fun memberTag(id: String) = "member-$id"

/** Человек семьи глазами правил (`FamilyRules`). */
internal fun MemberInfo.person() = Person(id, role, hasApp, left)

/** Кто смотрит: его строка в семье; нет (только что вышел) — без прав. */
internal fun FamilyInfo.actor(account: Account): Person =
    members.firstOrNull { it.id == account.personId }?.person() ?: Person(account.personId, com.akenory.semsovet.core.family.Role.RELATIVE, left = true)

/** Запрос экрана: ошибка — строкой на экране, удача — [onOk]. */
class FamilyCalls(private val scope: kotlinx.coroutines.CoroutineScope) {
    var busy by mutableStateOf(false)
        private set
    var error: String? by mutableStateOf(null)

    fun run(action: suspend () -> Outcome<*>, onOk: () -> Unit = {}) {
        if (busy) return
        busy = true
        error = null
        scope.launch {
            when (val r = action()) {
                is Outcome.Ok -> onOk()
                is Outcome.Failed -> error = r.message
            }
            busy = false
        }
    }
}

@Composable
private fun ErrorLine(text: String?) {
    if (text != null) Text(text, style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.kumachText)
}

/**
 * «Новая семья» (01-family п. 1.2): после первого входа, если семьи нет. Своё имя и название — человек
 * становится владельцем. Кого пригласили — сканирует QR-код или вставляет ссылку («Вас пригласили?»).
 * [notice] — почему прежней семьи больше нет.
 */
@Composable
fun NewFamilyScreen(session: Session, account: Account, notice: String?) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val phone = LocalPhone.current
    val links = LocalLinks.current
    val scope = rememberCoroutineScope()
    val calls = remember { FamilyCalls(scope) }
    var name by rememberSaveable { mutableStateOf(account.name) }
    var familyName by rememberSaveable { mutableStateOf("") }
    // Экран без оболочки с вкладками: сам отступает от часов, полосы жестов и клавиатуры.
    Column(Modifier.fillMaxSize().background(colors.paper).windowInsetsPadding(WindowInsets.safeDrawing)) {
        BackTopBar("Новая семья", onBack = null)
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = Spacing.l),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.widthIn(max = 520.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                if (notice != null) Banner(notice)
                Text(
                    "Вы будете владельцем семьи. Остальных позовёте приглашением — это займёт минуту.",
                    style = SemsovetTheme.type.bodyLarge,
                    color = colors.ink,
                )
                TextInput("Как вас зовут", name, { name = it }, placeholder = "Паша", tag = PERSON_NAME_TAG)
                TextInput("Название семьи", familyName, { familyName = it }, placeholder = "Семья Ивановых", helper = "Его видят только свои", tag = FAMILY_NAME_TAG)
                ErrorLine(calls.error)
                MainButton("Создать семью", onClick = { calls.run({ session.family.create(familyName, name) }) }, modifier = Modifier.fillMaxWidth(), busy = calls.busy)
                Spacer(Modifier.height(Spacing.l))
                Card {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Link, size = 48.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text("Вас пригласили?", style = SemsovetTheme.type.titleMedium, color = colors.ink)
                            Text("Отсканируйте QR-код или вставьте ссылку из сообщения", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                        }
                    }
                    Row(Modifier.padding(start = 50.dp, top = Spacing.xs)) {
                        TextAction("Сканировать QR-код", onClick = {
                            phone.scanQr(onFound = links::open, onFail = { sheets.show { InfoSheet("Камера не открылась", it) } })
                        })
                        TextAction("Вставить ссылку", onClick = { sheets.show { JoinSheet(session, needsName = account.name.isBlank()) } })
                    }
                }
                TextAction("Выйти", onClick = { scope.launch { session.logout() } }, modifier = Modifier.align(Alignment.CenterHorizontally))
            }
        }
    }
}

/**
 * «Семья» (01-family п. 1.2–1.3): люди с подписями, «Ждут ответа» с «Отменить», «Добавить без приложения»,
 * «Мои телефоны», «Настройки семьи»; главная кнопка — «Пригласить». Кнопки — по `FamilyRules`: чего нельзя,
 * того не видно. [selected] — что открыто справа на разложенном Fold.
 */
@Composable
fun FamilyScreen(
    session: Session,
    account: Account,
    state: FamilyState?,
    selected: String?,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
    scroll: ScrollState,
    zone: TimeZone,
) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val calls = remember { FamilyCalls(scope) }
    val family = state?.family
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Семья", onBack)
        if (family == null) {
            Text("Загружаем…", modifier = Modifier.padding(Spacing.screen), style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
            return@Column
        }
        val actor = family.actor(account)
        val canInvite = FamilyRules.invite(actor) == null
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = if (canInvite) 96.dp else Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
            ) {
                Text(FamilyTexts.summary(family), modifier = Modifier.padding(horizontal = Spacing.xs), style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
                ErrorLine(calls.error)
                val (stayed, left) = family.members.withIndex().partition { !it.value.left }
                Group {
                    stayed.forEach { (index, member) ->
                        ListRow(
                            member.name,
                            FamilyTexts.memberSubtitle(member, account.personId, family.ownerId, zone),
                            leading = { Avatar(member.name, index) },
                            modifier = Modifier.testTag(memberTag(member.id)),
                            selected = selected == "$MEMBER${member.id}",
                            onClick = { onOpen("$MEMBER${member.id}") },
                        )
                    }
                }
                if (family.invites.isNotEmpty()) {
                    SectionTitle("Ждут ответа")
                    Group {
                        family.invites.forEach { invite ->
                            val (title, sub) = FamilyTexts.inviteRow(invite, family.members, zone)
                            ListRow(title, sub, leading = { RowIcon(Icons.UserPlus) }, trailing = {
                                TextAction("Отменить", onClick = { calls.run({ session.family.cancelInvite(invite.id) }) })
                            })
                        }
                    }
                }
                if (left.isNotEmpty()) {
                    SectionTitle("Вышли из семьи")
                    Group {
                        left.forEach { (index, member) ->
                            ListRow(
                                member.name,
                                "Желания остались у семьи",
                                leading = { Avatar(member.name, index) },
                                selected = selected == "$MEMBER${member.id}",
                                onClick = { onOpen("$MEMBER${member.id}") },
                            )
                        }
                    }
                }
                Group(Modifier.padding(top = Spacing.s)) {
                    if (canInvite) {
                        ListRow("Добавить без приложения", "Профиль ведут взрослые", leading = { RowIcon(Icons.User) }, onClick = {
                            sheets.show { ProfileSheet(session) }
                        })
                    }
                    ListRow(
                        "Важные даты",
                        "Дни рождения, праздники и свои",
                        leading = { RowIcon(Icons.Calendar) },
                        modifier = Modifier.testTag(DATES_ROW_TAG),
                        selected = selected == DATES,
                        onClick = { onOpen(DATES) },
                    )
                    ListRow(
                        "Мои телефоны",
                        "Где вы вошли в Семсовет",
                        leading = { RowIcon(Icons.Phone) },
                        modifier = Modifier.testTag(DEVICES_ROW_TAG),
                        selected = selected == DEVICES,
                        onClick = { onOpen(DEVICES) },
                    )
                    ListRow(
                        "Настройки семьи",
                        "Название, праздники, категории, выход",
                        leading = { RowIcon(Icons.Sliders) },
                        selected = selected == SETTINGS,
                        onClick = { onOpen(SETTINGS) },
                    )
                }
            }
            if (canInvite) {
                MainButton(
                    "Пригласить",
                    onClick = { sheets.show { InviteSheet(session, zone) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}

const val DEVICES = "devices"
const val SETTINGS = "settings"
const val MEMBER = "member/"
const val LOGIN = "login/"

/**
 * Человек семьи: имя, роль, «Пригласить на этот профиль» (профиль без телефона), «Передать семью»,
 * «Удалить из семьи», «Войти на его телефоне» (QR-код без почты, шаг 1.8б). Что нельзя по `FamilyRules` — не
 * показывается.
 */
@Composable
fun MemberScreen(
    session: Session,
    account: Account,
    state: FamilyState?,
    memberId: String,
    onBack: (() -> Unit)?,
    onOpen: (String) -> Unit,
    zone: TimeZone,
    profile: Profile,
    today: LocalDate,
) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val calls = remember { FamilyCalls(scope) }
    val family = state?.family
    val index = family?.members?.indexOfFirst { it.id == memberId } ?: -1
    val member = family?.members?.getOrNull(index)
    Column(Modifier.fillMaxSize()) {
        BackTopBar(member?.name.orEmpty(), onBack)
        if (family == null || member == null) {
            Text("Этого человека уже нет в семье", modifier = Modifier.padding(Spacing.screen), style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
            return@Column
        }
        val actor = family.actor(account)
        val target = member.person()
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.l), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(Spacing.xs)) {
                Avatar(member.name, index, size = 72.dp)
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                    Text(member.name, style = SemsovetTheme.type.headlineMedium, color = colors.ink)
                    val subtitle = FamilyTexts.memberSubtitle(member, account.personId, family.ownerId, zone)
                    val age = profile.birthday?.let { " · " + Profiles.ageLine(it, today) }.orEmpty()
                    Text(subtitle + age, style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
                }
            }
            ErrorLine(calls.error)
            // Профиль правит сам человек, а ребёнка и профиль без телефона — ещё и взрослые (как имя).
            val canProfile = FamilyRules.rename(family.actor(account), member.person()) == null
            val showSizes = { sheets.show { SizesSheet(session, member, profile, today) } }
            ProfileCards(profile, member, canProfile, today, onSizes = showSizes)
            val canRename = FamilyRules.rename(actor, target) == null
            val canRole = !member.left && FamilyRules.changeRole(actor, target, member.role, family.ownerId) == null
            val canHandOver = FamilyRules.handOver(actor, target) == null
            val canTransfer = FamilyRules.transferOwner(actor, target, family.ownerId) == null
            // Почту человека телефон не знает: код показываем тем, у кого её точно нет или кто ребёнок; если почта
            // есть, сервер ответит, что входить нужно по ней.
            val canLogin = (!member.hasApp || member.role == com.akenory.semsovet.core.family.Role.CHILD) &&
                FamilyRules.childLogin(actor, target, targetHasEmail = false) == null
            if (canProfile) {
                Group {
                    ListRow("О себе", "Дата рождения, «люблю» и «не дарить»", leading = { RowIcon(Icons.Pencil) }, onClick = {
                        sheets.show { AboutSheet(session, member, profile, today) }
                    })
                    ListRow("Размеры", if (profile.sizes.isEmpty()) "Одежда, обувь, рост" else "Изменить", leading = { RowIcon(Icons.Ruler) }, onClick = showSizes)
                }
            }
            if (canRename || canRole || canHandOver || canTransfer || canLogin) {
                Group {
                    if (canRename) ListRow("Имя", member.name, leading = { RowIcon(Icons.User) }, onClick = { sheets.show { NameSheet(session, member) } })
                    if (canRole) ListRow("Роль", member.role.title, leading = { RowIcon(Icons.Sliders) }, onClick = { sheets.show { RoleSheet(session, member) } })
                    if (canLogin) {
                        ListRow("Войти на его телефоне", "QR-код для входа без почты", leading = { RowIcon(Icons.Qr) }, onClick = { onOpen("$LOGIN${member.id}") })
                    }
                    if (canHandOver) {
                        ListRow("Пригласить на этот профиль", "Профиль станет его — со списком желаний", leading = { RowIcon(Icons.UserPlus) }, onClick = {
                            sheets.show { InviteSheet(session, zone, profile = member) }
                        })
                    }
                    if (canTransfer) {
                        ListRow("Передать семью", "Владельцем станет ${member.name}", leading = { RowIcon(Icons.UserPlus) }, onClick = {
                            sheets.show {
                                ConfirmSheet(
                                    title = "Передать семью?",
                                    text = "Владельцем станет ${member.name}. Вы останетесь взрослым в семье.",
                                    confirm = "Передать",
                                ) { calls.run({ session.family.transferOwner(member.id) }) }
                            }
                        })
                    }
                }
            }
            if (FamilyRules.remove(actor, target, family.ownerId) == null) {
                val forget = member.left
                TextAction(
                    if (forget) "Удалить его данные" else "Удалить из семьи",
                    onClick = {
                        sheets.show {
                            ConfirmSheet(
                                title = if (forget) "Удалить данные: ${member.name}?" else "Удалить из семьи: ${member.name}?",
                                text = if (forget) {
                                    "Список желаний и всё, что связано с этим человеком, сотрётся у всей семьи."
                                } else {
                                    "Желания останутся у семьи с пометкой «вышел». На телефоне этого человека данные семьи сотрутся."
                                },
                                confirm = "Удалить",
                            ) { calls.run({ session.family.remove(member.id, forget) }, onOk = { if (forget) onBack?.invoke() }) }
                        }
                    },
                    modifier = Modifier.offset(x = (-12).dp),
                )
            }
        }
    }
}

/**
 * «Настройки семьи»: название (взрослый), праздники в важных датах (взрослый, шаг 1.10а), «Выйти из семьи»
 * (не владелец), «Удалить семью» (владелец). [settings] — запись настроек семьи с телефона.
 */
@Composable
fun FamilySettingsScreen(session: Session, account: Account, state: FamilyState?, settings: Map<String, String?>, onBack: (() -> Unit)?) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val calls = remember { FamilyCalls(scope) }
    val family = state?.family
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Настройки семьи", onBack)
        if (family == null) return@Column
        val actor = family.actor(account)
        var name by rememberSaveable(family.name) { mutableStateOf(family.name) }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            ErrorLine(calls.error)
            if (FamilyRules.renameFamily(actor) == null) {
                TextInput("Название семьи", name, { name = it }, helper = "Его видят только свои", tag = FAMILY_NAME_TAG)
                if (name.trim() != family.name) {
                    TextAction("Сохранить", onClick = { calls.run({ session.family.rename(name) }) }, modifier = Modifier.offset(x = (-12).dp))
                }
            } else {
                Text(family.name, style = SemsovetTheme.type.titleMedium, color = colors.ink)
            }
            if (ImportantDates.canEdit(actor)) {
                HolidaySwitches(session, settings)
                WishCategoriesSection(session, settings)
            }
            Spacer(Modifier.height(Spacing.s))
            if (FamilyRules.leave(actor, family.ownerId) == null) {
                TextAction("Выйти из семьи", onClick = {
                    sheets.show {
                        ConfirmSheet(
                            title = "Выйти из «${family.name}»?",
                            text = "Ваши желания останутся у семьи с пометкой «вышел». Данные семьи на этом телефоне сотрутся.",
                            confirm = "Выйти",
                        ) { calls.run({ session.family.leave() }) }
                    }
                }, modifier = Modifier.offset(x = (-12).dp))
            }
            if (FamilyRules.deleteFamily(actor, family.ownerId) == null) {
                val warning = FamilyTexts.deleteFamilyWarning(family, account.personId)
                TextAction("Удалить семью", onClick = {
                    sheets.show {
                        ConfirmSheet(
                            title = "Удалить «${family.name}»?",
                            text = listOfNotNull(warning?.let { "$it." }, "Списки желаний, приглашения и всё семейное сотрётся сразу.").joinToString(" "),
                            confirm = "Удалить семью",
                        ) { calls.run({ session.family.delete() }) }
                    }
                }, modifier = Modifier.offset(x = (-12).dp))
                Text(
                    "Чтобы выйти из семьи, сначала передайте её другому взрослому: «Семья» → человек → «Передать семью».",
                    style = SemsovetTheme.type.bodySmall,
                    color = colors.inkMuted,
                )
            }
        }
    }
}
