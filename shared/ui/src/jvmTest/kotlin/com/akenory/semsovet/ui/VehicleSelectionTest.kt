package com.akenory.semsovet.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.garage.*
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class VehicleSelectionTest {
    @Test fun modelAndNicknameCannotOverrideBodyArt() {
        val golf = Car("demo", "me", "Дача", make = "Volkswagen", model = "Golf")
        assertEquals(Body.HATCH, golf.shape())
        assertEquals(Body.HATCH, golf.copy(make = "Kia", model = "Ceed").shape())
        val plain = Car("demo", "me", "")
        for (title in listOf("Golf V", "Гольф 5", "VW Golf 2006")) {
            assertEquals(plain.shape(), plain.copy(name = title).shape())
        }
        for ((make, models) in catalogue) for ((model, body) in models) {
            val car = Car("demo", "me", "Golf V", make = make, model = model, body = "GOLF")
            assertEquals(body, car.shape(), "$make $model")
        }
    }

    @Test fun catalogueUsesModelNamesWithoutGenerations() {
        assertTrue("Golf" in modelsFor("Volkswagen"))
        val generation = Regex("""(?:^|\s)(?:I{1,3}|IV|VI{0,3}|IX|X|Mk\s*\d+)$""", RegexOption.IGNORE_CASE)
        for ((make, models) in catalogue) {
            assertEquals(emptyList(), models.keys.filter { generation.containsMatchIn(it) }, make)
        }
    }

    @Test fun preserveCustomModelAndName() {
        val old = Car("demo", "me", "Мой Golf V", make = "Volkswagen", model = "Golf V")
        assertEquals("Мой Golf V", old.displayName)
        assertEquals("Golf", old.catalogueModel)
        assertEquals(Body.HATCH, old.shape())
        assertEquals("Golf Variant", old.copy(model = "Golf Variant").catalogueModel)
        assertEquals("Golf V", old.copy(make = "Другая").catalogueModel)
        assertEquals("Golf VII", old.copy(model = "Golf VII").catalogueModel)
    }

    @Test fun savedCatalogueChoiceUsesPlainModelOnOpenAndSave() = runComposeUiTest {
        val old = Car("demo", "me", "Гольф", make = "Volkswagen", model = "Golf V", body = "HATCH", version = 1)
        val stored = mutableStateOf(old)
        setContent {
            SemsovetTheme {
                key(stored.value.version) {
                    Surface(Modifier.size(352.dp, 730.dp).testTag("legacy")) {
                        Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CarForm(stored.value, emptyList(), "me", false) { car, _ ->
                                stored.value = car.copy(version = car.version + 1)
                            }
                        }
                    }
                }
            }
        }
        fun checkForm() {
            onNodeWithText("Гольф").assertIsDisplayed()
            onNodeWithText("Golf V", substring = true).assertDoesNotExist()
            onNode(hasText("Golf") and hasSetTextAction()).assertIsDisplayed()
            onNode(hasText("Golf") and !hasSetTextAction()).assertIsSelected()
            onNodeWithText("Хэтчбек").assertIsSelected()
            onNodeWithText("2006", substring = true).assertDoesNotExist()
        }
        checkForm()
        onNodeWithTag("legacy").saveGarageScreen("golf-reopened")
        onNodeWithText("Сохранить автомобиль").performScrollTo().performClick()
        checkForm()
        assertEquals(old.copy(model = "Golf", version = 2), stored.value)
    }

    @Test fun changingSavedModelClearsGeneratedNameAndYear() = runComposeUiTest {
        val stored = mutableStateOf(Car("demo", "me", "Volkswagen Golf V 2006",
            make = "Volkswagen", model = "Golf V", year = 2006, body = "GOLF", version = 1))
        setContent {
            SemsovetTheme(darkTheme = true) {
                key(stored.value.version) {
                    Surface(Modifier.size(352.dp, 730.dp).testTag("edit")) {
                        Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            CarForm(stored.value, emptyList(), "me", false) { car, _ ->
                                stored.value = car.copy(version = car.version + 1)
                            }
                        }
                    }
                }
            }
        }
        fun tap(label: String) = onNode(hasText(label) and !hasSetTextAction()).performScrollTo().performClick()
        onNodeWithText("Volkswagen Golf 2006").assertExists()
        onNodeWithText("Golf V", substring = true).assertDoesNotExist()
        tap("Tiguan")
        onNodeWithText("2006", substring = true).assertDoesNotExist()
        onNodeWithText("Кроссовер").assertIsSelected()
        tap("Golf")
        onNodeWithText("2006").assertExists()
        tap("Toyota")
        tap("Camry")
        onNodeWithText("Golf", substring = true).assertDoesNotExist()
        onNodeWithText("2006", substring = true).assertDoesNotExist()
        tap("Сохранить автомобиль")
        onNodeWithText("Toyota Camry").assertExists()
        assertEquals("Toyota Camry", stored.value.name)
        assertEquals(null, stored.value.year)
        assertEquals("SEDAN", stored.value.body)
        onNodeWithText("2006", substring = true).assertDoesNotExist()
        onNodeWithTag("edit").saveGarageScreen("camry-reopened")
    }

    @Test fun repairLegacyBodyOnSave() = runComposeUiTest {
        val old = Car("demo", "me", "Семейная", make = "Volkswagen", model = "Tiguan",
            year = 2017, body = "GOLF", version = 3)
        var saved: Car? = null
        setContent {
            SemsovetTheme {
                Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                    CarForm(old, emptyList(), "me", false) { car, _ -> saved = car }
                }
            }
        }
        onNodeWithText("Кроссовер").assertIsSelected()
        onNodeWithText("Сохранить автомобиль").performScrollTo().performClick()
        assertEquals(old.copy(body = "CROSS"), saved)
    }

    @Test fun changingModelKeepsCustomNameAndExplicitColor() = runComposeUiTest {
        val old = Car("demo", "me", "Дача", make = "Volkswagen", model = "Golf V",
            year = 2006, paint = 0x173660, body = "HATCH", version = 1)
        var saved: Car? = null
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(1f, 1.6f)) {
                SemsovetTheme {
                    Column(Modifier.width(320.dp).verticalScroll(rememberScrollState())) {
                        CarForm(old, emptyList(), "me", false) { car, _ -> saved = car }
                    }
                }
            }
        }
        onNodeWithText("Модель").performTextClearance()
        onNodeWithText("2006").assertDoesNotExist()
        onNodeWithText("Модель").performTextReplacement("tiguan")
        onNodeWithText("Кроссовер").assertIsSelected()
        onNodeWithText("Сохранить автомобиль").performScrollTo().performClick()
        assertEquals(old.copy(model = "tiguan", year = null, body = "CROSS"), saved)
    }

    @Test fun golfToTiguan() = runComposeUiTest {
        var saved: Car? = null
        setContent {
            SemsovetTheme {
                Surface(Modifier.size(352.dp, 730.dp).testTag("form")) {
                    Column(Modifier.padding(horizontal = 16.dp).verticalScroll(rememberScrollState()).padding(vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        CarForm(Car("car", "me", ""), emptyList(), "me", false) { car, _ -> saved = car }
                    }
                }
            }
        }
        fun tap(label: String) = onNode(hasText(label) and !hasSetTextAction()).performScrollTo().performClick()
        onNodeWithText("Golf", substring = true).assertDoesNotExist()
        onNodeWithText("2006", substring = true).assertDoesNotExist()
        tap("Volkswagen")
        onNodeWithText("Golf V", substring = true).assertDoesNotExist()
        tap("Golf")
        onNode(hasText("Golf") and hasSetTextAction()).assertIsDisplayed()
        onNode(hasText("Golf") and !hasSetTextAction()).assertIsSelected()
        onNodeWithText("Хэтчбек").assertIsSelected()
        onNodeWithText("2006").assertDoesNotExist()
        onNodeWithTag("form").saveGarageScreen("golf-hatch")
        onNodeWithText("Год выпуска").performTextReplacement("2006")
        tap("Tiguan")
        onNodeWithText("2006").assertDoesNotExist()
        onNodeWithText("Кроссовер").assertIsSelected()
        onNodeWithContentDescription("Кроссовер").assertExists()
        onNodeWithTag("form").saveGarageScreen("tiguan-cross")
        val bodies = onNode(hasScrollToIndexAction())
        bodies.performScrollToIndex(11)
        onNodeWithText("Микроавтобус").assertExists()
        onNodeWithText("Кузов · Кроссовер").assertIsDisplayed()
        onNodeWithText("Golf V · 5 дверей").assertDoesNotExist()
        onNodeWithTag("form").saveGarageScreen("tiguan-end")
        tap("Фургон")
        onNodeWithText("Кузов · Фургон").assertIsDisplayed()
        tap("Tiguan")
        onNodeWithText("Фургон").assertIsSelected()
        onNodeWithText("Год выпуска").performTextReplacement("2019")
        tap("Toyota")
        tap("Camry")
        onNodeWithText("2019").assertDoesNotExist()
        onNodeWithText("Седан").assertIsSelected()
        onNodeWithText("Год выпуска").performTextReplacement("2020")
        tap("Сохранить автомобиль")
        val car = checkNotNull(saved)
        assertEquals("SEDAN", car.body)
        assertEquals("Toyota Camry 2020", car.name)
        assertEquals(2020, car.year)
    }
}
