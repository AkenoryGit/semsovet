package com.akenory.semsovet.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.account.DeviceTexts
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Card
import com.akenory.semsovet.ui.components.ConfirmSheet
import com.akenory.semsovet.ui.components.IconTile
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

fun deviceTag(id: Long) = "device-$id"

/**
 * Список «Мои телефоны»: загружается с сервера при открытии. Хранится над веткой «широкий / узкий»
 * (в [MoreTab]): при сложении Fold экран переезжает из правой панели в стопку, а список не перезапрашивается.
 */
class DevicesHolder(private val session: Session, private val scope: CoroutineScope) {
    var devices: List<DeviceInfo>? by mutableStateOf(null)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var busy: Boolean by mutableStateOf(false)
        private set

    fun load() {
        if (busy) return
        busy = true
        scope.launch {
            when (val r = session.devices()) {
                is Outcome.Ok -> {
                    devices = r.value
                    error = null
                }
                is Outcome.Failed -> error = r.message
            }
            busy = false
        }
    }

    /** Выйти на [device]: другой телефон — сервер забывает его токен; свой — выход со стиранием данных. */
    fun signOut(device: DeviceInfo) {
        scope.launch {
            when (val r = session.signOutDevice(device)) {
                is Outcome.Ok -> devices = devices?.filter { it.id != device.id }
                is Outcome.Failed -> error = r.message
            }
        }
    }
}

/**
 * «Мои телефоны» (01-family п. 1.1): где человек вошёл; на потерянном — «Выйти на этом телефоне», на своём —
 * «Выйти». Оба — с подтверждением в шторке. [onBack] — null на разложенном Fold (экран в правой панели).
 */
@Composable
fun DevicesScreen(holder: DevicesHolder, onBack: (() -> Unit)?, clock: () -> Long, zone: TimeZone) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Мои телефоны", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
        ) {
            holder.error?.let { message ->
                Text(message, style = SemsovetTheme.type.bodyMedium, color = colors.kumachText)
                TextAction("Повторить", onClick = holder::load, modifier = Modifier.offset(x = (-12).dp))
            }
            val devices = holder.devices
            if (devices == null) {
                if (holder.error == null) Text("Загружаем…", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
                return@Column
            }
            val now = clock()
            devices.forEach { device ->
                Card(Modifier.testTag(deviceTag(device.id))) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Icons.Phone)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(device.name.ifBlank { DeviceTexts.platform(device.platform) }, style = SemsovetTheme.type.titleMedium, color = colors.ink)
                            Text(DeviceTexts.subtitle(device, now, zone), style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                        }
                    }
                    TextAction(
                        if (device.current) "Выйти" else "Выйти на этом телефоне",
                        onClick = {
                            sheets.show {
                                if (device.current) {
                                    ConfirmSheet(
                                        title = "Выйти на этом телефоне?",
                                        text = "Данные семьи на этом телефоне сотрутся. После входа по почте они вернутся с сервера.",
                                        confirm = "Выйти",
                                    ) { holder.signOut(device) }
                                } else {
                                    ConfirmSheet(
                                        title = "Выйти на «${device.name}»?",
                                        text = "Семсовет на том телефоне сотрёт данные семьи, как только выйдет на связь. Войти снова можно по почте.",
                                        confirm = "Выйти",
                                    ) { holder.signOut(device) }
                                }
                            }
                        },
                        modifier = Modifier.padding(top = Spacing.s).offset(x = (-12).dp),
                    )
                }
            }
            Text(
                "Потеряли телефон — выйдите на нём здесь: Семсовет на нём сотрёт данные семьи, как только телефон выйдет на связь.",
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs),
                style = SemsovetTheme.type.bodySmall,
                color = colors.inkMuted,
            )
        }
    }
}
