package com.akenory.semsovet.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/** Отступы. Сетка — 4 dp. */
object Spacing {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val xxxl = 48.dp

    /** Поля экрана: сложенный Fold и iPhone — 16, разложенный Fold (от 600 dp) — 24. */
    val screen = 16.dp
    val screenWide = 24.dp

    /** Внутри карточки и между карточками в списке. */
    val card = 16.dp
    val cardGap = 12.dp

    /** Внутри шторки. */
    val sheet = 24.dp
}

/** Размеры. Всё, на что нажимают, — не меньше [touch]. */
object Sizes {
    val touch = 48.dp
    val mainButton = 56.dp
    val button = 48.dp
    val chip = 40.dp
    val field = 56.dp
    val tabBar = 72.dp
    val listItem = 64.dp
    val avatar = 40.dp
    val avatarLarge = 56.dp
    val iconTile = 56.dp
    val shopTile = 88.dp
    val icon = 24.dp
    val iconSmall = 20.dp
    val checkbox = 24.dp
    val sheetHandle = 32.dp
}

/** Скругления. Чипы — «таблетки», главные кнопки — 16, плитки товаров — 18, карточки — 22, шторки — 28 сверху. */
object Corners {
    val action = RoundedCornerShape(16.dp)
    val pill = RoundedCornerShape(percent = 50)
    val checkbox = RoundedCornerShape(8.dp)
    val field = RoundedCornerShape(14.dp)
    val iconTile = RoundedCornerShape(16.dp)
    val shopTile = RoundedCornerShape(18.dp)
    val card = RoundedCornerShape(22.dp)
    val sheet = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
    val dialog = RoundedCornerShape(28.dp)
}

/** Те же скругления для готовых компонентов Material 3. */
val SemsovetShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalSemsovetColors = staticCompositionLocalOf { LightColors }

/**
 * Тема «Семсовета». Свои компоненты берут цвета из [SemsovetTheme.colors];
 * готовые компоненты Material 3 — из схемы [toMaterialColorScheme], собранной из тех же цветов.
 */
@Composable
fun SemsovetTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = if (darkTheme) DarkColors else LightColors
    CompositionLocalProvider(LocalSemsovetColors provides colors) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = semsovetTypography(),
            shapes = SemsovetShapes,
            content = content,
        )
    }
}

object SemsovetTheme {
    val colors: SemsovetColors
        @Composable @ReadOnlyComposable
        get() = LocalSemsovetColors.current

    val type: Typography
        @Composable @ReadOnlyComposable
        get() = MaterialTheme.typography
}

/**
 * Роли Material 3 из цветов «Семсовета». Все роли заданы явно, чтобы фиолетовые цвета
 * Material по умолчанию нигде не просочились.
 *
 * primary — «Кумач-текст», а не «Кумач»: Material красит им текст (TextButton, ссылки),
 * и в тёмной теме насыщенный кумач на тёмном фоне не дотягивает до 4,5 : 1.
 * Главная кнопка «Семсовета» — своя, она заливается «Кумачом» с белой надписью в обеих темах.
 */
fun SemsovetColors.toMaterialColorScheme(): ColorScheme {
    val base = if (isDark) darkColorScheme() else lightColorScheme()
    return base.copy(
        primary = kumachText,
        onPrimary = onInk,
        primaryContainer = blush,
        onPrimaryContainer = kumachText,
        inversePrimary = kumach,
        secondary = ink,
        onSecondary = onInk,
        secondaryContainer = sunken,
        onSecondaryContainer = ink,
        tertiary = pine,
        onTertiary = onPine,
        tertiaryContainer = pineSoft,
        onTertiaryContainer = pineText,
        background = paper,
        onBackground = ink,
        surface = paper,
        onSurface = ink,
        surfaceVariant = sunken,
        onSurfaceVariant = inkMuted,
        surfaceTint = Color.Transparent,
        inverseSurface = ink,
        inverseOnSurface = onInk,
        error = kumachText,
        onError = onInk,
        errorContainer = blush,
        onErrorContainer = kumachText,
        outline = outline,
        outlineVariant = line,
        scrim = Color.Black,
        surfaceBright = tile,
        surfaceDim = sunken,
        surfaceContainerLowest = tile,
        surfaceContainerLow = tile,
        surfaceContainer = tile,
        surfaceContainerHigh = tile,
        surfaceContainerHighest = sunken,
    )
}
