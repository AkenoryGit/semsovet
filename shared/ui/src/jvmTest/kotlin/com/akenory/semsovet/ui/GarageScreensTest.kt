package com.akenory.semsovet.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.*
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class GarageScreensTest {
    @Test fun screens() {
        for (dark in listOf(false, true)) for ((label, dims) in mapOf("iphone" to (390.dp to 740.dp), "android" to Folded, "fold" to Unfolded)) runComposeUiTest {
            val phone = TestPhone()
            val person = checkNotNull(phone.session.family.state.value).account.personId
            phone.server.garageCars["a"] = Car("a",person,"Семейная",184200,make = "Toyota", model = "Camry", year = 2020, version = 1,
                tasks = listOf(GarageTask("oil","Заменить масло", Urgency.NOW, atKm=184200)))
            showApp(phone, size = { dims }, dark = dark, platform = if (label=="iphone") Platform.IOS else Platform.ANDROID)
            fun snap(tag: String) = onNodeWithTag(tag).saveGarageScreen("$label-$dark-$tag")
            waitForText("Заменить масло", substring = true)
            snap("preview-home")
            onNodeWithTag("tab-MORE").performClick()
            snap("preview-more")
            onNodeWithTag("more-garage").performClick()
            waitForText("Нужно сделать", substring=true)
            snap("preview-car")
        }
    }
}

@OptIn(ExperimentalTestApi::class)
internal fun SemanticsNodeInteraction.saveGarageScreen(name: String) {
    val map = captureToImage().toPixelMap()
    kotlin.test.assertTrue(map.width > 0 && map.height > 0)
    val dir = java.io.File("build/reports/garage").apply { mkdirs() }
    val img = java.awt.image.BufferedImage(map.width, map.height, java.awt.image.BufferedImage.TYPE_INT_ARGB)
    for (y in 0 until map.height) for (x in 0 until map.width) img.setRGB(x, y, map[x, y].toArgb())
    javax.imageio.ImageIO.write(img, "png", java.io.File(dir, "$name.png"))
}
