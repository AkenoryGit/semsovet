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
import com.akenory.semsovet.ui.Folded
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.Unfolded
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.theme.SemsovetTheme
import kotlin.test.Test

@OptIn(ExperimentalTestApi::class)
class AppShellTest {
    @Test
    fun foldedShowsTabsAtBottomAndOnePane() = runComposeUiTest {
        showApp(TestPhone())

        onNodeWithTag(TAB_BAR_TAG).assertExists()
        onNodeWithTag(RAIL_TAG).assertDoesNotExist()
        onNodeWithTag(DETAIL_PANE_TAG).assertDoesNotExist()
        onNodeWithTag(tabTag(Tab.HOME)).assertIsSelected()
    }

    @Test
    fun unfoldedShowsRailAndTwoPanes() = runComposeUiTest {
        showApp(TestPhone(), size = { Unfolded }, dark = true)

        onNodeWithTag(RAIL_TAG).assertExists()
        onNodeWithTag(TAB_BAR_TAG).assertDoesNotExist()
        // Главная — одной колонкой (карточки); две панели — в разделах, например в «Покупках».
        onNodeWithTag(tabTag(Tab.SHOP)).performClick()
        onNodeWithTag(DETAIL_PANE_TAG).assertExists()
    }

    @Test
    fun tabsSwitch() = runComposeUiTest {
        showApp(TestPhone())

        onNodeWithTag(tabTag(Tab.MENU)).performClick()

        onNodeWithTag(tabTag(Tab.MENU)).assertIsSelected()
        onNodeWithTag(tabTag(Tab.HOME)).assertIsNotSelected()
        onNodeWithTag(com.akenory.semsovet.ui.menu.MENU_WEEK_TAG).assertExists()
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

