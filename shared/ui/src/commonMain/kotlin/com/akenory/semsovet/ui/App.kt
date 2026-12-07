package com.akenory.semsovet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.ui.components.BackHandlerFn
import com.akenory.semsovet.ui.components.NoBack
import com.akenory.semsovet.ui.components.SheetHost
import com.akenory.semsovet.ui.login.LoginFlow
import com.akenory.semsovet.ui.login.UpdateScreen
import com.akenory.semsovet.ui.more.MoreTab
import com.akenory.semsovet.ui.shell.AppShell
import com.akenory.semsovet.ui.shell.TabIcons
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

/**
 * Всё приложение — один экран Compose: его показывают MainActivity на Android и iosApp на iPhone.
 * Тема — как у телефона: светлая или тёмная. Без входа — экраны входа, со входом — вкладки, со старой
 * версией — «Обновите Семсовет» (шаг 1.7а).
 *
 * @param session вход на этом телефоне: платформа создаёт её один раз (`androidSession`, `iosSession`).
 * @param platform чья сборка: «Обновите» подсказывает, где взять новую.
 * @param backHandler системная «Назад» (на Android — `BackHandler`): с экрана кода — к почте, из «Мои телефоны» —
 *   в «Ещё», с вкладки, отличной от Главной, — на Главную; с Главной приложение закрывается.
 * @param clock часы телефона, миллисекунды UTC; [zone] — его пояс. Тесты подставляют свои.
 */
@Composable
fun SemsovetApp(
    session: Session,
    darkTheme: Boolean = isSystemInDarkTheme(),
    platform: Platform = Platform.ANDROID,
    backHandler: BackHandlerFn = NoBack,
    clock: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    zone: TimeZone = TimeZone.currentSystemDefault(),
) {
    SemsovetTheme(darkTheme) {
        SheetHost(backHandler) { back ->
            val state by session.state.collectAsState()
            // При запуске: действует ли вход (вдруг с другого телефона из «Мои телефоны» вышли) и свежий профиль.
            LaunchedEffect(session) { session.refresh() }
            when (val s = state) {
                SessionState.SignedOut -> LoginFlow(session, back, clock)
                is SessionState.SignedIn -> SignedInApp(session, s.account, back, clock, zone)
                is SessionState.UpdateRequired -> UpdateScreen(s.message, platform, session)
            }
        }
    }
}

/** Вкладки вошедшего. Выбранная вкладка и открытые «Мои телефоны» — над веткой «широкий / узкий» в оболочке. */
@Composable
private fun SignedInApp(session: Session, account: Account, backHandler: BackHandlerFn, clock: () -> Long, zone: TimeZone) {
    // Хранится имя: так оно переживает и пересоздание окна, и выгрузку из памяти.
    var saved by rememberSaveable { mutableStateOf(Tab.HOME.name) }
    var devicesOpen by rememberSaveable { mutableStateOf(false) }
    val tab = Tab.fromSaved(saved)
    val inDevices = tab == Tab.MORE && devicesOpen
    backHandler(inDevices || tab != Tab.HOME) {
        if (inDevices) devicesOpen = false else saved = Tab.HOME.name
    }
    AppShell(selected = tab, onSelect = { saved = it.name }) { current ->
        when (current) {
            Tab.MORE -> MoreTab(session, account, devicesOpen, onDevices = { devicesOpen = it }, clock = clock, zone = zone)
            else -> EmptyTab(current)
        }
    }
}

/** Вкладка, раздела которой ещё нет (шаг 1.1): заголовок и пара слов, что здесь будет. */
@Composable
private fun EmptyTab(tab: Tab) {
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
