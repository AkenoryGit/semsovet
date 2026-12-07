package com.akenory.semsovet.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.IconTile
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.datetime.TimeZone

const val DEVICES_ROW_TAG = "more-devices"

/**
 * Вкладка «Ещё» (шаг 1.7а): кто вошёл и «Мои телефоны» — пока нет экрана «Семья» (шаг 1.10), где им место по ТЗ.
 * На сложенном Fold и iPhone «Мои телефоны» открываются стопкой поверх списка, на разложенном — справа.
 *
 * @param devicesOpen открыты ли «Мои телефоны» — хранится в приложении, над веткой «широкий / узкий», как и
 *   сам список ([DevicesHolder]): сложение Fold не закрывает экран и не перезапрашивает список.
 */
@Composable
fun MoreTab(
    session: Session,
    account: Account,
    devicesOpen: Boolean,
    onDevices: (Boolean) -> Unit,
    clock: () -> Long,
    zone: TimeZone,
) {
    val scope = rememberCoroutineScope()
    val holder = remember(session) { DevicesHolder(session, scope) }
    LaunchedEffect(devicesOpen) { if (devicesOpen) holder.load() }
    val wide = LocalWide.current
    TwoPane(
        list = {
            if (devicesOpen && !wide) {
                DevicesScreen(holder, onBack = { onDevices(false) }, clock = clock, zone = zone)
            } else {
                MoreMenu(account, selected = devicesOpen && wide, onDevices = { onDevices(true) })
            }
        },
        detail = {
            if (devicesOpen) {
                DevicesScreen(holder, onBack = null, clock = clock, zone = zone)
            } else {
                Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                    Text(
                        "Выберите слева, что открыть",
                        modifier = Modifier.widthIn(max = 320.dp),
                        style = SemsovetTheme.type.bodyMedium,
                        color = SemsovetTheme.colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    )
}

/** Список «Ещё»: кто вошёл, «Мои телефоны». Документы, семья, даты и настройки придут со своими шагами. */
@Composable
private fun MoreMenu(account: Account, selected: Boolean, onDevices: () -> Unit) {
    val colors = SemsovetTheme.colors
    Column(Modifier.fillMaxSize()) {
        TopBar("Ещё")
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            val email = account.email
            val title = account.name.ifBlank { email ?: "Вы вошли" }
            val subtitle = if (account.name.isNotBlank()) email else "Вы вошли по этой почте"
            Column(Modifier.clip(Corners.card), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Row(
                    Modifier.fillMaxWidth().background(colors.tile).heightIn(min = 72.dp).padding(start = Spacing.l, end = Spacing.m, top = Spacing.s, bottom = Spacing.s),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconTile(Icons.User)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, style = SemsovetTheme.type.titleMedium, color = colors.ink)
                        if (subtitle != null) Text(subtitle, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                    }
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .background(if (selected) colors.blush else colors.tile)
                        .clickable(role = Role.Button, onClick = onDevices)
                        .heightIn(min = 72.dp)
                        .padding(start = Spacing.l, end = Spacing.m, top = Spacing.s, bottom = Spacing.s)
                        .testTag(DEVICES_ROW_TAG),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    IconTile(Icons.Phone)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Мои телефоны", style = SemsovetTheme.type.titleMedium, color = colors.ink)
                        Text("Где вы вошли в Семсовет", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                    }
                    Icon(Icons.Chevron, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
                }
            }
        }
    }
}
