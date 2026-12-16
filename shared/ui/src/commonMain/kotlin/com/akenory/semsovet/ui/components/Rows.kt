package com.akenory.semsovet.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing

// Строки списков и поля форм (design.md → «Компоненты», макеты «Семьи» шага 0.4).

/**
 * Поле ввода: подпись над полем, Плитка, Рамка 1,5 dp, скругление 14; в фокусе — Кумач 2 dp, ошибка — строка
 * под полем ([error]), подсказка — [helper]. Имена — с большой буквы.
 */
@Composable
fun TextInput(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    helper: String? = null,
    error: String? = null,
    tag: String = "",
    words: Boolean = true,
    onDone: () -> Unit = {},
) {
    val colors = SemsovetTheme.colors
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val focus = LocalFocusManager.current
    val (width, color) = when {
        error != null -> 2.dp to colors.kumachText
        focused -> 2.dp to colors.kumach
        else -> 1.5.dp to colors.outline
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = SemsovetTheme.type.bodySmall.copy(fontWeight = FontWeight.Medium), color = colors.inkMuted)
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier.fillMaxWidth().testTag(tag),
            singleLine = true,
            textStyle = SemsovetTheme.type.bodyLarge.copy(color = colors.ink),
            cursorBrush = SolidColor(colors.kumach),
            interactionSource = interaction,
            keyboardOptions = KeyboardOptions(
                capitalization = if (words) KeyboardCapitalization.Sentences else KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                imeAction = ImeAction.Done,
            ),
            // «Готово» на клавиатуре делает своё и убирает клавиатуру: иначе на iPhone её не закрыть.
            keyboardActions = KeyboardActions(onDone = {
                onDone()
                focus.clearFocus()
            }),
            decorationBox = { inner ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.field)
                        .clip(Corners.field)
                        .background(colors.tile)
                        .border(width, color, Corners.field)
                        .padding(horizontal = Spacing.l),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) Text(placeholder, style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted)
                    inner()
                }
            },
        )
        when {
            error != null -> Text(error, style = SemsovetTheme.type.bodySmall, color = colors.kumachText)
            helper != null -> Text(helper, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        }
    }
}

/** Группа строк: общая карточка со скруглением 22, строки через 1 dp. */
@Composable
fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Corners.card).border(1.dp, SemsovetTheme.colors.line, Corners.card), verticalArrangement = Arrangement.spacedBy(1.dp), content = content)
}

/**
 * Строка списка: значок или аватар ([leading]), заголовок, подпись; нажатие ([onClick]) — со стрелкой,
 * [trailing] — своё действие справа (не больше одного). [selected] — открыта справа на разложенном Fold.
 */
@Composable
fun ListRow(
    title: String,
    subtitle: String?,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null,
) {
    val colors = SemsovetTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .background(if (selected) colors.blush else colors.tile)
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier)
            .heightIn(min = 72.dp)
            .padding(start = Spacing.l, end = if (trailing != null) Spacing.xs else Spacing.m, top = Spacing.s, bottom = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink)
            if (!subtitle.isNullOrEmpty()) Text(subtitle, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        }
        when {
            trailing != null -> trailing()
            onClick != null -> Icon(Icons.Chevron, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
        }
    }
}

/**
 * Цвета людей (`tokens.json` → `people`, белая буква на каждом — контраст от 4,5 : 1) — по порядку вступления,
 * как в макетах: Паша, Аня, Тёма, Нина.
 */
private val AvatarColors = listOf(0xFF3B6EA8, 0xFFB2456B, 0xFF277A60, 0xFF9C6420, 0xFF6E56A6, 0xFF1F7383, 0xFFA5523A, 0xFF58616E).map { Color(it) }

/** Аватар: первая буква имени на цветном круге (фото — шаг 1.10). */
@Composable
fun Avatar(name: String, index: Int, size: Dp = Sizes.avatar, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(AvatarColors[index.mod(AvatarColors.size)]),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.trim().take(1).uppercase().ifEmpty { "?" },
            style = SemsovetTheme.type.titleMedium.copy(fontSize = (size.value * 0.42f).sp),
            color = Color.White,
        )
    }
}

/** Значок в строке: плитка 40 dp. */
@Composable
fun RowIcon(icon: ImageVector) = IconTile(icon, size = Sizes.avatar)

/** Заголовок раздела списка: «Ждут ответа». */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = Spacing.xs, top = Spacing.s).semantics { heading() },
        style = SemsovetTheme.type.titleSmall,
        color = SemsovetTheme.colors.inkMuted,
    )
}

/** Полоса с пояснением и одним действием: «Аккаунт удалится 14.12 · Отменить». */
@Composable
fun Banner(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: () -> Unit = {}) {
    val colors = SemsovetTheme.colors
    Row(
        modifier.fillMaxWidth().clip(Corners.card).background(colors.blush).padding(start = Spacing.l, end = Spacing.xs, top = Spacing.xs, bottom = Spacing.xs).heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, modifier = Modifier.weight(1f).padding(vertical = Spacing.s), style = SemsovetTheme.type.bodyMedium, color = colors.ink)
        if (action != null) TextAction(action, onClick = onAction)
    }
}

/** Выбор роли или другого варианта: круг-переключатель, название и что он даёт; выбранный — Румянец и Кумач. */
@Composable
fun OptionCard(title: String, text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) colors.blush else colors.tile)
            .border(if (selected) 2.dp else 1.5.dp, if (selected) colors.kumach else colors.line, shape)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.padding(top = 1.dp).size(24.dp).clip(CircleShape).border(2.dp, if (selected) colors.kumach else colors.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Box(Modifier.size(12.dp).clip(CircleShape).background(colors.kumach))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink)
            Text(text, style = SemsovetTheme.type.bodySmall, color = if (selected) colors.ink else colors.inkMuted)
        }
    }
}
