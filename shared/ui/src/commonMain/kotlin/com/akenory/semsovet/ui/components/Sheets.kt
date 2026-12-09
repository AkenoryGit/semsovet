package com.akenory.semsovet.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing

/** «Назад» системы: платформа даёт свой обработчик (на Android — `BackHandler` из activity-compose), как в Персоналке. */
typealias BackHandlerFn = @Composable (enabled: Boolean, onBack: () -> Unit) -> Unit

/** Без системной «Назад» (iPhone, тесты без неё). */
val NoBack: BackHandlerFn = { _, _ -> }

/** Открытая шторка — поверх всего приложения, вкладки тоже под затемнением. */
class Sheets {
    var content: (@Composable ColumnScope.() -> Unit)? by mutableStateOf(null)
        private set

    fun show(content: @Composable ColumnScope.() -> Unit) {
        this.content = content
    }

    fun hide() {
        content = null
    }
}

val LocalSheets = staticCompositionLocalOf<Sheets> { error("Нет SheetHost") }

const val SHEET_TAG = "sheet"

/**
 * Место для шторок (design.md → «Компоненты»): Плитка, скругление 28 сверху, ручка 32 × 4, затемнение 40 %
 * (в тёмной теме 60 %). Нажатие на затемнение и «Назад» закрывают шторку; пока она открыта, «Назад» экранов
 * под ней не срабатывает ([content] получает обработчик с этим условием).
 *
 * Нажатие по пустому месту — на экране или в шторке — убирает клавиатуру: на iPhone у неё нет своей кнопки
 * «Скрыть», а у клавиатуры цифр нет и «Готово». Кнопки и поля нажатие забирают себе, до этого места оно не доходит.
 */
@Composable
fun SheetHost(backHandler: BackHandlerFn, content: @Composable (BackHandlerFn) -> Unit) {
    val sheets = remember { Sheets() }
    val open = sheets.content
    val guarded: BackHandlerFn = { enabled, onBack -> backHandler(enabled && sheets.content == null, onBack) }
    val focus = LocalFocusManager.current
    CompositionLocalProvider(LocalSheets provides sheets) {
        Box(Modifier.fillMaxSize().hidesKeyboardOnTap(focus)) {
            content(guarded)
            if (open != null) {
                Sheet(onDismiss = sheets::hide, focus = focus) { open() }
            }
        }
    }
    backHandler(open != null) { sheets.hide() }
}

/** Нажатие, которое никто под пальцем не забрал (не кнопка, не поле), убирает клавиатуру. */
private fun Modifier.hidesKeyboardOnTap(focus: FocusManager): Modifier =
    pointerInput(focus) { detectTapGestures { focus.clearFocus() } }

@Composable
private fun BoxScope.Sheet(onDismiss: () -> Unit, focus: FocusManager, content: @Composable ColumnScope.() -> Unit) {
    val colors = SemsovetTheme.colors
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = if (colors.isDark) 0.6f else 0.4f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Закрыть", onClick = onDismiss),
    )
    Column(
        Modifier
            .align(Alignment.BottomCenter)
            // Высокая шторка не заходит под часы и вырез камеры.
            .windowInsetsPadding(WindowInsets.statusBars)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .clip(Corners.sheet)
            .background(colors.tile)
            // Нажатие по самой шторке не доходит до затемнения под ней, а клавиатуру убирает.
            .hidesKeyboardOnTap(focus)
            // Шторка стоит над клавиатурой, а не под ней: поле и главная кнопка видны, пока печатаешь.
            .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
            .testTag(SHEET_TAG),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .padding(top = Spacing.m, bottom = Spacing.s)
                .size(width = Sizes.sheetHandle, height = 4.dp)
                .clip(Corners.pill)
                .background(colors.outline),
        )
        // Высокая шторка (размеры, профиль) на сложенном Fold с клавиатурой прокручивается.
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = Spacing.sheet, end = Spacing.sheet, top = Spacing.s, bottom = Spacing.l),
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            content()
        }
    }
}

/**
 * Подтверждение в шторке (design.md → «Шторка»): заголовок, пояснение, главная кнопка [confirm] и «Отмена»
 * текстом. Шторка закрывается до действия.
 */
@Composable
fun ColumnScope.ConfirmSheet(title: String, text: String, confirm: String, onConfirm: () -> Unit) {
    val sheets = LocalSheets.current
    val colors = SemsovetTheme.colors
    Text(title, style = SemsovetTheme.type.titleLarge, color = colors.ink)
    Text(text, style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        MainButton(confirm, onClick = {
            sheets.hide()
            onConfirm()
        }, modifier = Modifier.fillMaxWidth())
        TextAction("Отмена", onClick = sheets::hide)
    }
}

/** Сообщение в шторке: заголовок, пояснение и «Понятно». */
@Composable
fun ColumnScope.InfoSheet(title: String, text: String) {
    val sheets = LocalSheets.current
    val colors = SemsovetTheme.colors
    Text(title, style = SemsovetTheme.type.titleLarge, color = colors.ink)
    Text(text, style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
    MainButton("Понятно", onClick = sheets::hide, modifier = Modifier.fillMaxWidth())
}
