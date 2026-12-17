package com.akenory.semsovet.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.garage.*
import com.akenory.semsovet.ui.resources.Res
import com.akenory.semsovet.ui.resources.vehicle_golf
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

@OptIn(ExperimentalTestApi::class)
class VehicleSelectionTest {
    @Test fun modelArtIsNotABody() {
        val old = Car("demo", "me", "Golf V", body = "GOLF")
        assertEquals(Body.HATCH, old.shape())
        assertEquals(Res.drawable.vehicle_golf, old.vehicleSprite())
        assertEquals(Body.WAGON.sprite, old.copy(body = "WAGON").vehicleSprite())
        for ((make, models) in catalogue) for ((model, body) in models) {
            val car = old.copy(make = make, model = model)
            assertEquals(body, car.shape(), "$make $model")
            val sprite = if (make == "Volkswagen" && model == "Golf V") Res.drawable.vehicle_golf else body.sprite
            assertEquals(sprite, car.vehicleSprite(), "$make $model")
        }
        assertNotEquals(Res.drawable.vehicle_golf, old.copy(make = "Toyota", model = "Golf V").vehicleSprite())
        assertEquals(Body.HATCH.sprite, old.copy(make = "Kia", model = "Ceed").vehicleSprite())
        assertEquals(Body.SEDAN.sprite, old.copy(make = "Volkswagen", model = "Golf VI").vehicleSprite())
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
        tap("Volkswagen")
        tap("Golf V")
        onNodeWithText("Хэтчбек").assertIsSelected()
        onNodeWithText("2006").assertDoesNotExist()
        onNodeWithTag("form").saveGarageScreen("golf-hatch")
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
        onNodeWithText("Седан").assertIsSelected()
        tap("Сохранить автомобиль")
        val car = checkNotNull(saved)
        assertEquals("SEDAN", car.body)
        assertEquals("Toyota Camry 2019", car.name)
        assertEquals(2019, car.year)
    }
}
