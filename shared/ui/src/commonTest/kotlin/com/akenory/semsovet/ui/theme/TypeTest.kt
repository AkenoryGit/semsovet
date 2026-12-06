package com.akenory.semsovet.ui.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertTrue

class TypeTest {
    @Test
    fun noTextSmallerThan14sp() {
        val t = buildTypography(FontFamily.Default, FontFamily.Default)
        val styles = mapOf(
            "displayLarge" to t.displayLarge, "displayMedium" to t.displayMedium, "displaySmall" to t.displaySmall,
            "headlineLarge" to t.headlineLarge, "headlineMedium" to t.headlineMedium, "headlineSmall" to t.headlineSmall,
            "titleLarge" to t.titleLarge, "titleMedium" to t.titleMedium, "titleSmall" to t.titleSmall,
            "bodyLarge" to t.bodyLarge, "bodyMedium" to t.bodyMedium, "bodySmall" to t.bodySmall,
            "labelLarge" to t.labelLarge, "labelMedium" to t.labelMedium, "labelSmall" to t.labelSmall,
        )
        styles.forEach { (name, style) ->
            assertTrue(style.fontSize.value >= 14f, "$name: ${style.fontSize} — мельче 14 sp текста нет")
            assertTrue(style.lineHeight.value >= style.fontSize.value, "$name: высота строки меньше кегля")
        }
        assertTrue(t.labelSmall.fontSize == 14.sp)
    }
}
