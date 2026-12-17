package com.akenory.semsovet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.garage.Body
import com.akenory.semsovet.ui.garage.BodyPicker
import com.akenory.semsovet.ui.garage.VehicleArt
import com.akenory.semsovet.ui.theme.SemsovetTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class VehicleArtTest {
    @Test fun modelAndManualChoiceStayVisible() = runComposeUiTest {
        val draft = mutableStateOf(Car("demo", "me", ""))
        setContent {
            SemsovetTheme {
                Column(Modifier.width(320.dp)) {
                    BodyPicker(draft.value) { draft.value = draft.value.copy(body = it.name) }
                    VehicleArt(draft.value, Modifier.size(260.dp, 155.dp))
                }
            }
        }
        onNodeWithText("Седан").assertIsSelected()
        onNodeWithText("Хэтчбек").performClick()
        onNodeWithContentDescription("Хэтчбек").assertIsDisplayed()
        runOnIdle { draft.value = draft.value.copy(make = "Volkswagen", model = "Golf V", body = "") }
        onNodeWithText("Хэтчбек").assertIsSelected().assertIsDisplayed()
        onNode(hasScrollToIndexAction()).performScrollToIndex(11)
        onNodeWithText("Микроавтобус").performClick()
        onNodeWithContentDescription("Микроавтобус").assertIsDisplayed()
    }

    @Test fun sameBodyHasSamePixelsForAllModels() = runComposeUiTest {
        val cars = listOf(
            Car("a", "me", "Личная", make = "Volkswagen", model = "Golf V"),
            Car("b", "me", "Семейная", make = "Kia", model = "Ceed"),
            Car("c", "me", "Любое имя", body = "HATCH"),
        )
        // Сравниваем в одной позиции, чтобы одинаково округлялись полупрозрачные края.
        val current = mutableStateOf(cars.first())
        setContent { VehicleArt(current.value, Modifier.size(240.dp, 150.dp).testTag("preview")) }
        val renders = cars.map { car ->
            runOnIdle { current.value = car }
            waitForIdle()
            onNodeWithTag("preview").captureToImage().toPixelMap()
        }
        val expected = renders.last()
        for (actual in renders.dropLast(1)) {
            for (y in 0 until expected.height) for (x in 0 until expected.width)
                assertEquals(expected[x, y], actual[x, y])
        }
    }

    @Test fun allBodiesAndPaintColors() {
        assertEquals(12, Body.entries.map { it.sprite }.distinct().size)
        for (dark in listOf(false, true)) runComposeUiTest {
            val cars = Body.entries.map { Car("demo", "me", it.label, body = it.name) } +
                List(4) { Car("demo", "me", "Хэтчбек", body = Body.HATCH.name) }
            val colors = listOf(0x173660, 0xb32630, 0x216451, 0xabb1b6, 0xf1ad27, 0x5589c1,
                0x222326, 0xb32630, 0x704638, 0x216451, 0xf5f4ed, 0x5589c1, 0x173660, 0xb32630, 0xf5f4ed, 0x216451)
            setContent {
                SemsovetTheme(dark) {
                    Column(Modifier.background(SemsovetTheme.colors.paper).testTag("sheet")) {
                        cars.indices.chunked(4).forEach { line ->
                            Row {
                                line.forEach { index ->
                                    val car = cars[index].copy(paint = colors[index])
                                    Column(Modifier.size(240.dp, 174.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                        VehicleArt(car, Modifier.size(226.dp, 142.dp).testTag("car-$index"))
                                        Text(car.name, color = SemsovetTheme.colors.ink)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            waitForIdle()
            cars.indices.forEach { index ->
                val pixels = onNodeWithTag("car-$index").captureToImage().toPixelMap()
                val background = pixels[0, 0]
                val filled = (0 until pixels.height).sumOf { y ->
                    (0 until pixels.width).count { x -> pixels[x,y] != background }
                }
                assertTrue(filled in pixels.width * pixels.height / 5..pixels.width * pixels.height * 4 / 5, cars[index].name)
            }
            val navy = onNodeWithTag("car-12").captureToImage().toPixelMap()
            val red = onNodeWithTag("car-13").captureToImage().toPixelMap()
            var changed = 0
            var unchanged = 0
            for (y in 0 until navy.height) for (x in 0 until navy.width) {
                if (navy[x, y] == navy[0, 0]) continue
                if (navy[x, y] == red[x, y]) unchanged++
                if (red[x, y].red - navy[x, y].red > .15f) changed++
            }
            assertTrue(changed > 2000, "Краска должна меняться")
            assertTrue(unchanged > 2000, "Детали должны сохранять цвет")
            val pixels = onNodeWithTag("sheet").captureToImage().toPixelMap()
            val image = BufferedImage(pixels.width, pixels.height, BufferedImage.TYPE_INT_ARGB)
            for (y in 0 until pixels.height) for (x in 0 until pixels.width) image.setRGB(x, y, pixels[x,y].toArgb())
            val dir = File("build/reports/garage").apply { mkdirs() }
            ImageIO.write(image, "png", File(dir, "vehicles-$dark.png"))
        }
    }
}
