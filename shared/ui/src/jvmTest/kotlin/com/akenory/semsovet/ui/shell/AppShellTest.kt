package com.akenory.semsovet.ui.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.runComposeUiTest
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test

/** Сложенный Fold 8 и разложенный — размеры из ТЗ 06-home, п. 6.3. */
private val Folded = 476.dp to 752.dp
private val Unfolded = 932.dp to 704.dp

@OptIn(ExperimentalTestApi::class)
class AppShellTest {
    @Test
    fun foldedShowsTabsAtBottomAndOnePane() = runComposeUiTest {
        setContent { Box(Modifier.requiredSize(Folded.first, Folded.second)) { SemsovetApp(darkTheme = false) } }

        onNodeWithTag(TAB_BAR_TAG).assertExists()
        onNodeWithTag(RAIL_TAG).assertDoesNotExist()
        onNodeWithTag(DETAIL_PANE_TAG).assertDoesNotExist()
        onNodeWithTag(tabTag(Tab.HOME)).assertIsSelected()
    }

    @Test
    fun unfoldedShowsRailAndTwoPanes() = runComposeUiTest {
        setContent { Box(Modifier.requiredSize(Unfolded.first, Unfolded.second)) { SemsovetApp(darkTheme = true) } }

        onNodeWithTag(RAIL_TAG).assertExists()
        onNodeWithTag(TAB_BAR_TAG).assertDoesNotExist()
        onNodeWithTag(DETAIL_PANE_TAG).assertExists()
    }

    @Test
    fun tabsSwitch() = runComposeUiTest {
        setContent { Box(Modifier.requiredSize(Folded.first, Folded.second)) { SemsovetApp(darkTheme = false) } }

        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()

        onNodeWithTag(tabTag(Tab.GIFTS)).assertIsSelected()
        onNodeWithTag(tabTag(Tab.HOME)).assertIsNotSelected()
        onNodeWithText("Здесь будут подарки").assertExists()
    }

    @Test
    fun moreShowsWindowSizeForFoldCheck() = runComposeUiTest {
        setContent { Box(Modifier.requiredSize(Folded.first, Folded.second)) { SemsovetApp(darkTheme = false) } }

        onNodeWithTag(tabTag(Tab.MORE)).performClick()

        onNodeWithText("Окно: 476 × 752 dp").assertExists()
    }

    @Test
    fun foldingKeepsTabAndScreenState() = runComposeUiTest {
        var size by mutableStateOf(Unfolded)
        setContent {
            Box(Modifier.requiredSize(size.first, size.second)) {
                SemsovetTheme(darkTheme = false) {
                    var selected by remember { mutableStateOf(Tab.HOME) }
                    AppShell(selected = selected, onSelect = { selected = it }) {
                        // Обычный remember, не rememberSaveable: переживает сложение, только если экран не пересоздан.
                        var taps by remember { mutableIntStateOf(0) }
                        Button(onClick = { taps++ }) { Text("Нажато: $taps") }
                    }
                }
            }
        }

        onNodeWithTag(tabTag(Tab.MENU)).performClick()
        onNodeWithText("Нажато: 0").performClick()
        size = Folded
        waitForIdle()

        onNodeWithTag(TAB_BAR_TAG).assertExists()
        onNodeWithTag(tabTag(Tab.MENU)).assertIsSelected()
        onNodeWithText("Нажато: 1").assertExists()
    }
}

