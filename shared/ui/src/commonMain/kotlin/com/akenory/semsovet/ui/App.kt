package com.akenory.semsovet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.ui.shell.AppShell
import com.akenory.semsovet.ui.shell.TabIcons
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlin.math.roundToInt

/**
 * Всё приложение — один экран Compose: его показывают MainActivity на Android и (с шага 1.2) iosApp.
 * Тема — как у телефона: светлая или тёмная.
 */
@Composable
fun SemsovetApp(darkTheme: Boolean = isSystemInDarkTheme()) {
    SemsovetTheme(darkTheme) {
        // Выбранная вкладка — над веткой «широкий / узкий» в оболочке: сложение Fold её не сбрасывает.
        // Хранится имя: так оно переживает и пересоздание окна, и выгрузку из памяти.
        var saved by rememberSaveable { mutableStateOf(Tab.HOME.name) }
        // Окно во весь экран (edge-to-edge): его размер — размер экрана телефона в dp.
        BoxWithConstraints {
            val window = DpSize(maxWidth, maxHeight)
            AppShell(selected = Tab.fromSaved(saved), onSelect = { saved = it.name }) { tab ->
                EmptyTab(tab, window)
            }
        }
    }
}

/**
 * Вкладка, раздела которой ещё нет (шаг 1.1): заголовок и пара слов, что здесь будет.
 * В «Ещё» — размер окна в dp: так размеры Fold 8 сверяются без adb (макеты рисовались по оценке).
 */
@Composable
private fun EmptyTab(tab: Tab, window: DpSize) {
    val colors = SemsovetTheme.colors
    val (title, text) = when (tab) {
        Tab.HOME -> "Здесь будет «Сегодня»" to "Ближайшие праздники, что купить и что на ужин"
        Tab.SHOP -> "Здесь будут покупки" to "Общие списки: кто купил — у всех отметилось"
        Tab.GIFTS -> "Здесь будут подарки" to "Списки желаний и тайные голоса"
        Tab.MENU -> "Здесь будет меню" to "Что готовим на неделю и хотелки"
        Tab.MORE -> "Здесь будет остальное" to "Документы, семья, даты и настройки"
    }
    TwoPane(
        list = {
            Column(Modifier.fillMaxSize()) {
                TopBar(tab.title)
                Column(
                    modifier = Modifier.weight(1f).fillMaxSize().padding(Spacing.xxl),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.m, Alignment.CenterVertically),
                ) {
                    Box(
                        Modifier.size(Sizes.iconTile).background(colors.blush, Corners.iconTile),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(TabIcons.of(tab), contentDescription = null, tint = colors.kumachText, modifier = Modifier.size(26.dp))
                    }
                    Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink, textAlign = TextAlign.Center)
                    Text(
                        text = text,
                        modifier = Modifier.widthIn(max = 320.dp),
                        style = SemsovetTheme.type.bodyMedium,
                        color = colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                    if (tab == Tab.MORE) {
                        Text(
                            text = "Окно: ${window.width.value.roundToInt()} × ${window.height.value.roundToInt()} dp",
                            style = SemsovetTheme.type.bodySmall,
                            color = colors.inkMuted,
                        )
                    }
                }
            }
        },
        detail = {
            Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                Text(
                    text = "Здесь откроется карточка: желание, рецепт, документ",
                    modifier = Modifier.widthIn(max = 320.dp),
                    style = SemsovetTheme.type.bodyMedium,
                    color = colors.inkMuted,
                    textAlign = TextAlign.Center,
                )
            }
        },
    )
}
