package com.akenory.semsovet.ui.family

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.family.BirthdayInput
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.family.Profiles
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.family.SizeKind
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Banner
import com.akenory.semsovet.ui.components.Card
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

const val SIZES_CARD_TAG = "profile_sizes"
const val LIKES_CARD_TAG = "profile_likes"
const val BIRTHDAY_FIELD_TAG = "profile_birthday"
const val LOVES_FIELD_TAG = "profile_loves"
const val DONT_GIVE_FIELD_TAG = "profile_dont_give"

fun sizeTag(kind: SizeKind) = "size_${kind.field}"

/**
 * Профиль на экране человека (01-family п. 1.4, макет «Профиль Тёмы»): размеры с датой, «люблю» и «не дарить».
 * Пустое не показываем: кольца нет — нет клетки, размеров нет — нет карточки. Ребёнку через полгода после
 * размеров — мягкое «Пора обновить размеры» тем, кто может их поправить.
 */
@Composable
fun ProfileCards(profile: Profile, member: MemberInfo, canEdit: Boolean, today: LocalDate, onSizes: () -> Unit) {
    val colors = SemsovetTheme.colors
    if (canEdit && Profiles.sizesOutdated(profile, member.role, today)) {
        Banner("Дети растут быстро — пора обновить размеры", action = "Обновить", onAction = onSizes)
    }
    if (profile.sizes.isNotEmpty()) {
        Card(Modifier.testTag(SIZES_CARD_TAG)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text("Размеры", style = SemsovetTheme.type.titleMedium, color = colors.ink)
                profile.sizesAt?.let { Text(Profiles.sizesDate(it), style = SemsovetTheme.type.bodySmall, color = colors.inkMuted) }
            }
            Spacer(Modifier.size(Spacing.m))
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                profile.sizes.entries.sortedBy { it.key.ordinal }.chunked(2).forEach { pair ->
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                        pair.forEach { (kind, value) ->
                            Column(Modifier.weight(1f)) {
                                Text(kind.title, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                                Text(Profiles.sizeText(kind, value), style = SemsovetTheme.type.titleMedium, color = colors.ink)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
    if (profile.loves != null || profile.dontGive != null) {
        Card(Modifier.testTag(LIKES_CARD_TAG)) {
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
                profile.loves?.let { LikeLine(Icons.Heart, colors.kumachText, "Люблю", it) }
                profile.dontGive?.let { LikeLine(Icons.Ban, colors.inkMuted, "Не дарить", it) }
            }
        }
    }
}

@Composable
private fun LikeLine(icon: ImageVector, tint: Color, label: String, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.padding(top = 1.dp).size(Sizes.icon))
        Text(
            buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append("$label: ") }
                append(text)
            },
            style = SemsovetTheme.type.bodyLarge,
            color = SemsovetTheme.colors.ink,
        )
    }
}

/** Дата рождения, «люблю» и «не дарить». По дате рождения потом появится повод «День рождения» (шаг 2.6). */
@Composable
fun ColumnScope.AboutSheet(session: Session, member: MemberInfo, profile: Profile, today: LocalDate) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var birthday by remember { mutableStateOf(Profiles.birthdayText(profile.birthday)) }
    var loves by remember { mutableStateOf(profile.loves.orEmpty()) }
    var dontGive by remember { mutableStateOf(profile.dontGive.orEmpty()) }
    var error: String? by remember { mutableStateOf(null) }
    SheetTitle("О себе: ${member.name}", "Видят все в семье, родственники тоже")
    TextInput(
        "Дата рождения", birthday, { birthday = it; error = null },
        placeholder = "14.03.2019", error = error, tag = BIRTHDAY_FIELD_TAG, words = false,
    )
    TextInput("Люблю", loves, { loves = it }, placeholder = "настолки, кофе", tag = LOVES_FIELD_TAG)
    TextInput("Не дарить", dontGive, { dontGive = it }, placeholder = "цветы, сладкое", tag = DONT_GIVE_FIELD_TAG)
    MainButton("Сохранить", onClick = {
        when (val date = Profiles.birthday(birthday, today)) {
            is BirthdayInput.Wrong -> error = date.message
            is BirthdayInput.Ok -> {
                val after = profile.copy(birthday = date.date, loves = Profiles.line(loves), dontGive = Profiles.line(dontGive))
                scope.launch {
                    session.family.saveProfile(member.id, profile, after)
                    sheets.hide()
                }
            }
        }
    }, modifier = Modifier.fillMaxWidth())
}

/** Размеры (макет «Размеры Тёмы»): две клетки в ряд, пустая — «не знаем». Ребёнку — когда напомним обновить. */
@Composable
fun ColumnScope.SizesSheet(session: Session, member: MemberInfo, profile: Profile, today: LocalDate) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val input = remember { mutableStateMapOf<SizeKind, String>().apply { SizeKind.entries.forEach { put(it, profile.sizes[it].orEmpty()) } } }
    SheetTitle("Размеры: ${member.name}")
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.m)) {
        SizeKind.entries.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m)) {
                pair.forEach { kind ->
                    TextInput(
                        if (kind.unit != null) "${kind.title}, ${kind.unit}" else kind.title,
                        input[kind].orEmpty(),
                        { input[kind] = it.take(Profiles.SIZE_MAX) },
                        modifier = Modifier.weight(1f),
                        placeholder = "Не знаем",
                        tag = sizeTag(kind),
                        words = false,
                    )
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
    if (member.role == Role.CHILD) {
        Text(
            "Дети растут быстро: напомним обновить размеры через полгода, ${Dates.full(Profiles.sizesReminder(today))}.",
            style = SemsovetTheme.type.bodySmall,
            color = SemsovetTheme.colors.inkMuted,
        )
    }
    MainButton("Сохранить", onClick = {
        val after = Profiles.withSizes(profile, input.toMap(), today)
        scope.launch {
            session.family.saveProfile(member.id, profile, after)
            sheets.hide()
        }
    }, modifier = Modifier.fillMaxWidth())
}
