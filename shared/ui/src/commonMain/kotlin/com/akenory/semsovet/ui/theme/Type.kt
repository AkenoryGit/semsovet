package com.akenory.semsovet.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.akenory.semsovet.ui.resources.Res
import com.akenory.semsovet.ui.resources.inter_bold
import com.akenory.semsovet.ui.resources.inter_medium
import com.akenory.semsovet.ui.resources.inter_regular
import com.akenory.semsovet.ui.resources.inter_semibold
import com.akenory.semsovet.ui.resources.unbounded_bold
import com.akenory.semsovet.ui.resources.unbounded_extrabold
import com.akenory.semsovet.ui.resources.unbounded_semibold
import org.jetbrains.compose.resources.Font

// Шрифты лежат в composeResources/font, их собирает docs/design/system/make_fonts.py.
// Класс Res генерируется в пакет com.akenory.semsovet.ui.resources — так настроено
// compose.resources { packageOfResClass } в shared/ui/build.gradle.kts.

/** Inter — весь обычный текст: списки, кнопки, подписи. */
@Composable
fun interFontFamily(): FontFamily = FontFamily(
    Font(Res.font.inter_regular, FontWeight.Normal),
    Font(Res.font.inter_medium, FontWeight.Medium),
    Font(Res.font.inter_semibold, FontWeight.SemiBold),
    Font(Res.font.inter_bold, FontWeight.Bold),
)

/** Unbounded — заголовки экранов и разделов, суммы, надпись «СЕМСОВЕТ». Мелким текстом не используется. */
@Composable
fun unboundedFontFamily(): FontFamily = FontFamily(
    Font(Res.font.unbounded_semibold, FontWeight.SemiBold),
    Font(Res.font.unbounded_bold, FontWeight.Bold),
    Font(Res.font.unbounded_extrabold, FontWeight.ExtraBold),
)

/**
 * Шкала текста. Правило удобства: мельче 14 sp текста нет, даже у подписей вкладок.
 *
 * - headlineLarge — крупный заголовок без верхней панели
 * - headlineMedium — заголовок экрана в верхней панели («Подарки»), раздела, крупная сумма («12 000 ₽»)
 * - headlineSmall — заголовок большой карточки («Новый год · через 25 дней»)
 * - titleLarge — заголовок шторки и окна
 * - titleMedium — название в списке и в карточке желания
 * - bodyLarge — основной текст; bodySmall — подписи (цвет «Карандаш»)
 * - labelLarge — кнопки; labelMedium — чипы; labelSmall — вкладки, счётчики
 */
@Composable
fun semsovetTypography(): Typography {
    val inter = interFontFamily()
    val unbounded = unboundedFontFamily()
    return remember(inter, unbounded) { buildTypography(inter, unbounded) }
}

internal fun buildTypography(inter: FontFamily, unbounded: FontFamily): Typography {
    fun u(weight: FontWeight, size: Int, line: Int, spacing: Double = 0.0) = TextStyle(
        fontFamily = unbounded, fontWeight = weight,
        fontSize = size.sp, lineHeight = line.sp, letterSpacing = spacing.sp,
    )
    fun i(weight: FontWeight, size: Int, line: Int) = TextStyle(
        fontFamily = inter, fontWeight = weight,
        fontSize = size.sp, lineHeight = line.sp, letterSpacing = 0.sp,
    )
    return Typography(
        displayLarge = u(FontWeight.ExtraBold, 40, 46, -0.5),
        displayMedium = u(FontWeight.ExtraBold, 34, 40, -0.4),
        displaySmall = u(FontWeight.Bold, 30, 36, -0.3),
        headlineLarge = u(FontWeight.Bold, 28, 34, -0.3),
        headlineMedium = u(FontWeight.Bold, 22, 28, -0.2),
        headlineSmall = u(FontWeight.SemiBold, 18, 24),
        titleLarge = i(FontWeight.SemiBold, 20, 26),
        titleMedium = i(FontWeight.SemiBold, 17, 22),
        titleSmall = i(FontWeight.SemiBold, 15, 20),
        bodyLarge = i(FontWeight.Normal, 17, 24),
        bodyMedium = i(FontWeight.Normal, 15, 22),
        bodySmall = i(FontWeight.Normal, 14, 20),
        labelLarge = i(FontWeight.SemiBold, 16, 20),
        labelMedium = i(FontWeight.Medium, 15, 20),
        labelSmall = i(FontWeight.Medium, 14, 18),
    )
}

/** Цифры одной ширины — для цен и сумм в столбик: «1 200 ₽» и «12 000 ₽» встают ровно. */
fun TextStyle.tabularNumbers(): TextStyle = copy(fontFeatureSettings = "tnum")
