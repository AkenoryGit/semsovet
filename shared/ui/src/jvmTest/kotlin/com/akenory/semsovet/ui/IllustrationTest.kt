package com.akenory.semsovet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.ui.components.Art
import com.akenory.semsovet.ui.components.Illustration
import com.akenory.semsovet.ui.components.carArt
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class IllustrationTest {
    @Test fun golfNames() {
        for (name in listOf("Volkswagen Golf V", "VW Golf 2006", "Гольф 5", "Golf V 2006")) {
            assertEquals(Art.GOLF, carArt(name))
        }
        for (name in listOf("VW Golf VI", "Golf 7", "Golf 2015", "Поло")) {
            assertEquals(Art.GARAGE, carArt(name))
        }
    }

    @Test fun bothThemes() = runComposeUiTest {
        setContent {
            Row {
                for (dark in listOf(false, true)) SemsovetTheme(darkTheme = dark) {
                    Column(Modifier.background(SemsovetTheme.colors.paper)) {
                        Art.entries.chunked(3).forEach { group ->
                            Row {
                                group.forEach { art ->
                                    Illustration(art, Modifier.size(112.dp).padding(5.dp).testTag("$dark-$art"))
                                }
                            }
                        }
                    }
                }
            }
        }
        waitForIdle()
        for (dark in listOf(false, true)) for (art in Art.entries) {
            val pixels = onNodeWithTag("$dark-$art").captureToImage().toPixelMap()
            val background = pixels[0, 0]
            val painted = (0 until pixels.height).sumOf { y ->
                (0 until pixels.width).count { x -> pixels[x, y] != background }
            }
            assertTrue(painted > pixels.width * pixels.height / 10, "$art in dark=$dark")
        }
    }
}
