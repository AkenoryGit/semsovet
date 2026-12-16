package com.akenory.semsovet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.garage.EntryForm
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class GarageFieldsTest {
    @Test fun light() = checkForm(false)
    @Test fun dark() = checkForm(true)

    private fun checkForm(dark: Boolean) = runComposeUiTest {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                SemsovetTheme(dark) {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        EntryForm(Car("a", "me", "Golf V"), null, "2026-03-15", false) { _, _ -> }
                    }
                }
            }
        }
        val save = onNodeWithText("Сохранить запись")
        onNodeWithText("Название").performTextReplacement("Осмотр")
        save.assertIsEnabled()
        val date = onNodeWithText("Дата ГГГГ-ММ-ДД")
        date.performTextReplacement("2026-02-30")
        val warning = onNodeWithText("Введите дату, например 2026-03-15")
        warning.performScrollTo().assertIsDisplayed()
        save.assertIsNotEnabled()
        date.performTextReplacement("2026-02-28")
        warning.assertDoesNotExist()
        val cost = onNodeWithText("Фактические расходы, ₽")
        cost.performTextReplacement("12,345")
        save.assertIsNotEnabled()
        cost.performTextReplacement("12,34")
        save.performScrollTo().assertIsDisplayed().assertIsEnabled()
    }
}
