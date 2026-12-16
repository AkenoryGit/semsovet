package com.akenory.semsovet.ui.components

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.ui.resources.Res
import com.akenory.semsovet.ui.resources.app_mark
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import com.akenory.semsovet.ui.theme.unboundedFontFamily
import org.jetbrains.compose.resources.painterResource

// Общие компоненты по дизайн-системе (docs/design.md → «Компоненты»): главная кнопка, текстовая, поле,
// плитка значка, верхняя панель со «Назад», знак «7Я» и надпись «СЕМСОВЕТ».

/** Высота растёт с размером текста. Во время запроса сохраняем подпись и блокируем повторное нажатие. */
@Composable
fun MainButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    busy: Boolean = false,
    enabled: Boolean = true,
) {
    val colors = SemsovetTheme.colors
    Row(
        modifier = modifier
            .heightIn(min = Sizes.mainButton)
            .clip(Corners.action)
            .background(if (enabled || busy) colors.kumach else colors.sunken)
            .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.l, vertical = Spacing.m),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(Sizes.iconSmall), color = colors.onKumach, strokeWidth = 2.dp)
        Text(text, style = SemsovetTheme.type.labelLarge, textAlign = TextAlign.Center,
            color = if (enabled || busy) colors.onKumach else colors.inkMuted)
    }
}

/** Поле с постоянной подписью внутри рамки. Ошибка остаётся рядом с вводом и доступна диктору. */
@Composable
internal fun FormField(
    label: String,
    value: String,
    maxLength: Int,
    multiline: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    error: String? = null,
    change: (String) -> Unit,
) {
    val colors = SemsovetTheme.colors
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = value,
        onValueChange = { if (it.length <= maxLength) change(it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        textStyle = SemsovetTheme.type.bodyLarge,
        shape = Corners.field,
        singleLine = !multiline,
        minLines = if (multiline) 3 else 1,
        maxLines = if (multiline) 8 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = keyboard,
            imeAction = if (multiline) ImeAction.Default else ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        isError = error != null,
        supportingText = if (error == null) null else { { Text(error, color = colors.kumachText) } },
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = colors.tile, unfocusedContainerColor = colors.tile, errorContainerColor = colors.tile,
            focusedBorderColor = colors.kumach, unfocusedBorderColor = colors.outline, errorBorderColor = colors.kumachText,
            focusedLabelColor = colors.kumachText, unfocusedLabelColor = colors.inkMuted, errorLabelColor = colors.kumachText,
            focusedTextColor = colors.ink, unfocusedTextColor = colors.ink, errorTextColor = colors.ink,
        ),
    )
}

/**
 * Чип выбора (категория, фильтр): «таблетка» 40 dp, выбранный — Румянец с рамкой Кумач. Цель нажатия —
 * 48 dp по высоте.
 */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    Box(
        modifier = modifier
            .heightIn(min = Sizes.button)
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .heightIn(min = 40.dp)
                .clip(Corners.pill)
                .background(if (selected) colors.blush else colors.tile)
                .border(if (selected) 2.dp else 1.5.dp, if (selected) colors.kumach else colors.line, Corners.pill)
                .padding(horizontal = Spacing.l),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = SemsovetTheme.type.bodyMedium, color = colors.ink)
        }
    }
}

/** Текстовая кнопка: Кумач-текст без фона, 48 dp. */
@Composable
fun TextAction(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .heightIn(min = Sizes.button)
            .clip(Corners.pill)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = Spacing.m),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = SemsovetTheme.type.labelLarge, color = SemsovetTheme.colors.kumachText)
    }
}

/**
 * Поле почты: подпись над полем, Плитка, Рамка 1,5 dp, скругление 14; в фокусе — Кумач 2 dp, ошибка —
 * Кумач-текст и строка под полем ([error]).
 */
@Composable
fun EmailField(
    value: String,
    onValueChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    label: String = "Почта",
    error: String? = null,
    tag: String = "",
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
                capitalization = KeyboardCapitalization.None,
                autoCorrectEnabled = false,
                keyboardType = KeyboardType.Email,
                imeAction = ImeAction.Done,
            ),
            // «Готово» на клавиатуре делает своё и убирает клавиатуру: иначе на iPhone её не закрыть.
            keyboardActions = KeyboardActions(onDone = {
                onDone()
                focus.clearFocus()
            }),
            decorationBox = { inner ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = Sizes.field)
                        .clip(Corners.field)
                        .background(colors.tile)
                        .border(width, color, Corners.field)
                        .padding(horizontal = Spacing.l),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Mail, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) Text("Адрес почты", style = SemsovetTheme.type.bodyLarge, color = colors.inkMuted)
                        inner()
                    }
                }
            },
        )
        if (error != null) {
            Text(error, style = SemsovetTheme.type.bodySmall, color = colors.kumachText)
        }
    }
}

/** Плитка значка: скругление 16, Подложка и Графит (как строки «Семьи» в макетах). */
@Composable
fun IconTile(icon: ImageVector, size: Dp = Sizes.avatar, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    Box(modifier.size(size).clip(Corners.iconTile).background(colors.pineSoft), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = colors.pineText, modifier = Modifier.size(Sizes.icon))
    }
}

/** Верхняя панель экрана-стопки: «Назад» (если есть куда) и заголовок, Unbounded 22 sp. */
@Composable
fun BackTopBar(title: String, onBack: (() -> Unit)?, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    Row(
        modifier.fillMaxWidth().height(56.dp).padding(start = if (onBack != null) Spacing.xs else Spacing.l, end = Spacing.s),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        if (onBack != null) {
            Box(
                Modifier
                    .size(Sizes.touch)
                    .clip(Corners.pill)
                    .clickable(role = Role.Button, onClick = onBack, indication = ripple(), interactionSource = null)
                    .testTag(BACK_TAG),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Back, contentDescription = "Назад", tint = colors.ink, modifier = Modifier.size(Sizes.icon))
            }
        }
        Text(
            text = title,
            modifier = Modifier.weight(1f).wrapContentHeight(Alignment.CenterVertically).semantics { heading() },
            style = SemsovetTheme.type.headlineMedium,
            color = colors.ink,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

const val BACK_TAG = "back"

/** Надпись «СЕМСОВЕТ»: Unbounded 800, «СЕМ» — кумачом (в тёмной теме — Кумач-текст, чтобы читалось). */
@Composable
fun Wordmark(size: TextUnit, modifier: Modifier = Modifier) {
    val colors = SemsovetTheme.colors
    val red = if (colors.isDark) colors.kumachText else colors.kumach
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = red)) { append("СЕМ") }
            append("СОВЕТ")
        },
        modifier = modifier,
        style = SemsovetTheme.type.displaySmall.copy(fontFamily = unboundedFontFamily(), fontWeight = FontWeight.ExtraBold, fontSize = size, lineHeight = size * 1.1f),
        color = colors.ink,
        maxLines = 1,
    )
}

/**
 * Знак «7Я» — как иконка iPhone: кумачовый квадрат со скруглением 22 % и дом с «7Я» (`app_mark.xml`, собирает
 * `docs/design/icon/make_icon.py`). В приложении знак всегда кумачовый, в обеих темах.
 */
@Composable
fun AppMark(size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier
            .size(size)
            .clip(RoundedCornerShape(size * 0.2237f))
            .background(SemsovetTheme.colors.kumach),
    ) {
        Image(painterResource(Res.drawable.app_mark), contentDescription = "Семсовет", modifier = Modifier.fillMaxSize())
    }
}

/** Карточка: Плитка, скругление 22, внутри 16, без тени. */
@Composable
fun Card(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(Corners.card)
        .background(SemsovetTheme.colors.tile)
        .border(1.dp, SemsovetTheme.colors.line, Corners.card)
        .padding(Spacing.card)) {
        content()
    }
}
