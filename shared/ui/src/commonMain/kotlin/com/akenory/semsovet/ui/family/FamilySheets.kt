package com.akenory.semsovet.ui.family

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.FamilyTexts
import com.akenory.semsovet.core.family.Role as FamilyRole
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Invitation
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.OptionCard
import com.akenory.semsovet.ui.components.QrImage
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

const val INVITE_LINK_TAG = "invite-link"
const val JOIN_LINK_TAG = "join-link"
const val NAME_FIELD_TAG = "name-field"

/**
 * Запрос из шторки: пока идёт — повторное нажатие ничего не делает; ошибка — строкой в шторке.
 * Удача — [onOk], обычно закрыть шторку.
 */
internal class SheetCall {
    var busy by mutableStateOf(false)
    var error: String? by mutableStateOf(null)
}

internal typealias Run = (suspend () -> Outcome<*>, () -> Unit) -> Unit

@Composable
internal fun rememberCall(): Pair<SheetCall, Run> {
    val call = remember { SheetCall() }
    val scope = rememberCoroutineScope()
    val run: Run = { action, onOk ->
        if (!call.busy) {
            call.busy = true
            call.error = null
            scope.launch {
                when (val r = action()) {
                    is Outcome.Ok -> onOk()
                    is Outcome.Failed -> call.error = r.message
                }
                call.busy = false
            }
        }
    }
    return call to run
}

@Composable
internal fun SheetTitle(text: String, sub: String? = null) {
    val colors = SemsovetTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Text(text, style = SemsovetTheme.type.titleLarge, color = colors.ink)
        if (sub != null) Text(sub, style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
    }
}

@Composable
internal fun SheetError(text: String?) {
    if (text != null) Text(text, style = SemsovetTheme.type.bodySmall, color = SemsovetTheme.colors.kumachText)
}

/**
 * «Пригласить» (01-family п. 1.2): роль → «Создать приглашение» → ссылка, «Скопировать» и «Поделиться ссылкой».
 * Ссылка показывается один раз. На место профиля без телефона ([profile]) роль — его, выбора нет.
 */
@Composable
fun ColumnScope.InviteSheet(session: Session, zone: TimeZone, profile: MemberInfo? = null) {
    var role by remember { mutableStateOf(profile?.role ?: FamilyRole.ADULT) }
    var created by remember { mutableStateOf<InviteCreated?>(null) }
    val (call, run) = rememberCall()
    val done = created
    if (done != null) {
        InviteReady(done, zone)
        return
    }
    if (profile != null) {
        SheetTitle("Пригласить: ${profile.name}", "Человек войдёт в Семсовет, и профиль «${profile.name}» станет его — со списком желаний.")
    } else {
        SheetTitle("Кого пригласить?")
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FamilyRole.entries.forEach { option ->
                OptionCard(option.title, FamilyTexts.roleHint(option), selected = role == option, onClick = { role = option })
            }
        }
    }
    SheetError(call.error)
    MainButton("Создать приглашение", onClick = {
        run({ session.family.invite(role, profile?.id).also { if (it is Outcome.Ok) created = it.value } }, {})
    }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
}

/**
 * «Приглашение готово»: QR-код (его сканируют с экрана этого телефона, шаг 1.8б), ссылка с «Скопировать» и
 * главное — «Поделиться ссылкой».
 */
@Composable
private fun ColumnScope.InviteReady(created: InviteCreated, zone: TimeZone) {
    val colors = SemsovetTheme.colors
    val phone = LocalPhone.current
    var copied by remember { mutableStateOf(false) }
    SheetTitle(FamilyTexts.inviteTitle(created.role), "Одноразовое, действует ${FamilyTexts.until(created.expiresAt, zone)}")
    QrImage(created.link, 176.dp, "QR-код приглашения", modifier = Modifier.align(Alignment.CenterHorizontally))
    Row(
        Modifier.fillMaxWidth().height(Sizes.field).clip(Corners.field).background(colors.sunken).padding(start = Spacing.l, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            created.link.removePrefix("https://"),
            modifier = Modifier.weight(1f).testTag(INVITE_LINK_TAG),
            style = SemsovetTheme.type.bodyMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(
            Modifier.size(Sizes.touch).clip(Corners.pill).clickable(role = Role.Button, onClickLabel = "Скопировать ссылку") {
                phone.copy(created.link)
                copied = true
            },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Copy, contentDescription = "Скопировать ссылку", tint = colors.ink, modifier = Modifier.size(Sizes.icon))
        }
    }
    Text(
        if (copied) "Ссылка скопирована" else "Без приложения ссылка откроет страницу «Скачать Семсовет» — с APK для Android и TestFlight для iPhone.",
        style = SemsovetTheme.type.bodySmall,
        color = colors.inkMuted,
    )
    MainButton("Поделиться ссылкой", onClick = { phone.share(created.link) }, modifier = Modifier.fillMaxWidth())
}

/**
 * «Вас пригласили?» на «Новой семье»: вставить ссылку (или сообщение с ней целиком) → куда зовут →
 * «Войти в семью». Имя — если ещё не назвались. [initial] — ссылка уже есть (QR-код, `semsovet://`):
 * сразу видно, куда зовут.
 */
@Composable
fun ColumnScope.JoinSheet(session: Session, needsName: Boolean, initial: String? = null) {
    val sheets = LocalSheets.current
    var text by remember { mutableStateOf(initial.orEmpty()) }
    var name by remember { mutableStateOf("") }
    var invitation by remember { mutableStateOf<Invitation?>(null) }
    val (call, run) = rememberCall()
    if (initial != null) {
        LaunchedEffect(initial) {
            run({ session.family.preview(initial).also { if (it is Outcome.Ok) invitation = it.value } }, {})
        }
    }
    val found = invitation
    if (found == null) {
        SheetTitle("Ссылка-приглашение", "Вставьте ссылку из сообщения — можно всё сообщение целиком")
        TextInput("Ссылка", text, { text = it }, placeholder = "semsovet.planovo-app.ru/i/…", words = false, tag = JOIN_LINK_TAG, error = call.error)
        MainButton("Продолжить", onClick = {
            run({ session.family.preview(text).also { if (it is Outcome.Ok) invitation = it.value } }, {})
        }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
    } else {
        SheetTitle(FamilyTexts.invitation(found.preview), FamilyTexts.invitationDetails(found.preview))
        if (needsName) TextInput("Как вас зовут", name, { name = it }, placeholder = "Аня", tag = NAME_FIELD_TAG)
        SheetError(call.error)
        MainButton("Войти в семью", onClick = {
            run({ session.family.join(found.code, name) }, sheets::hide)
        }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
    }
    TextAction("Отмена", onClick = sheets::hide, modifier = Modifier.align(Alignment.CenterHorizontally))
}

/** «Добавить без приложения»: имя и роль (по умолчанию — ребёнок). Профиль ведут взрослые. */
@Composable
fun ColumnScope.ProfileSheet(session: Session) {
    val sheets = LocalSheets.current
    var name by remember { mutableStateOf("") }
    var role by remember { mutableStateOf(FamilyRole.CHILD) }
    val (call, run) = rememberCall()
    SheetTitle("Добавить без приложения", "Список желаний ведут взрослые. Потом профиль можно отдать человеку — приглашением.")
    TextInput("Имя", name, { name = it }, placeholder = "Тёма", tag = NAME_FIELD_TAG)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(FamilyRole.CHILD, FamilyRole.ADULT, FamilyRole.RELATIVE).forEach { option ->
            OptionCard(option.title, FamilyTexts.roleHint(option), selected = role == option, onClick = { role = option })
        }
    }
    SheetError(call.error)
    MainButton("Добавить", onClick = { run({ session.family.addProfile(name, role) }, sheets::hide) }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
}

/** Новое имя: своё или ребёнка и профиля без телефона. */
@Composable
fun ColumnScope.NameSheet(session: Session, member: MemberInfo) {
    val sheets = LocalSheets.current
    var name by remember { mutableStateOf(member.name) }
    val (call, run) = rememberCall()
    SheetTitle("Имя")
    TextInput("Как зовут", name, { name = it }, tag = NAME_FIELD_TAG, error = call.error)
    MainButton("Сохранить", onClick = { run({ session.family.changeMember(member.id, name = name) }, sheets::hide) }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
}

/** Новая роль человека. */
@Composable
fun ColumnScope.RoleSheet(session: Session, member: MemberInfo) {
    val sheets = LocalSheets.current
    var role by remember { mutableStateOf(member.role) }
    val (call, run) = rememberCall()
    SheetTitle("Роль: ${member.name}")
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FamilyRole.entries.forEach { option ->
            OptionCard(option.title, FamilyTexts.roleHint(option), selected = role == option, onClick = { role = option })
        }
    }
    SheetError(call.error)
    MainButton("Сохранить", onClick = { run({ session.family.changeMember(member.id, role = role) }, sheets::hide) }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
}

/**
 * Приглашение ребёнка на телефоне без входа (шаг 1.8б): куда зовут, имя — и сразу в семье, без почты.
 */
@Composable
fun ColumnScope.ChildInviteSheet(session: Session, invitation: Invitation) {
    val sheets = LocalSheets.current
    var name by remember { mutableStateOf(invitation.preview.personName.orEmpty()) }
    val (call, run) = rememberCall()
    SheetTitle(FamilyTexts.invitation(invitation.preview), "Почта не нужна: напишите имя — и вы в семье.")
    if (invitation.preview.personName == null) TextInput("Как тебя зовут", name, { name = it }, placeholder = "Тёма", tag = NAME_FIELD_TAG)
    SheetError(call.error)
    MainButton("Войти в семью", onClick = { run({ session.inviteLogin(invitation.code, name) }, sheets::hide) }, modifier = Modifier.fillMaxWidth(), busy = call.busy)
    TextAction("Отмена", onClick = sheets::hide, modifier = Modifier.align(Alignment.CenterHorizontally))
}
