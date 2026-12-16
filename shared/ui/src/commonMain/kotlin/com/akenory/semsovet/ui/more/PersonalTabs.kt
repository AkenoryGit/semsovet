package com.akenory.semsovet.ui.more

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.akenory.semsovet.core.layout.Tab
import kotlin.math.roundToInt

internal fun pinned(defaults: List<Tab>, raw: String?): List<Tab> {
    if (raw == null) return defaults
    val middle = raw.split(",").mapNotNull { name ->
        (defaults + Tab.GARAGE).find { it.name == name && it != Tab.HOME && it != Tab.MORE }
    }.distinct().take(3)
    return defaults.filter { it == Tab.HOME } + middle + Tab.MORE
}

@Composable
internal fun PersonalTabs(tabs: List<Tab>, defaults: List<Tab>, change: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    TextButton(onClick = { expanded = !expanded }) { Text("Настроить вкладки") }
    if (!expanded) return
    val selected = tabs - setOf(Tab.HOME, Tab.MORE)
    fun update(next: List<Tab>) = change(next.joinToString(",") { it.name })
    Text("До трёх разделов. Удерживайте строку и перетащите её.")
    (selected + ((defaults + Tab.GARAGE) - tabs.toSet())).forEachIndexed { index, tab ->
        key(tab) {
            var dy by remember { mutableFloatStateOf(0f) }
            val active = tab in selected
            fun move(to: Int) = update(selected.toMutableList().apply {
                add(to.coerceIn(0, lastIndex), removeAt(index))
            })
            Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).zIndex(if (dy == 0f) 0f else 1f)
                .graphicsLayer { translationY = dy }.pointerInput(tabs, tab) {
                    if (active) detectDragGesturesAfterLongPress(
                        onDragCancel = { dy = 0f },
                        onDragEnd = { move(index + (dy / size.height).roundToInt()); dy = 0f },
                    ) { event, delta -> event.consume(); dy += delta.y }
                }, verticalAlignment = Alignment.CenterVertically) {
                Checkbox(active, { update(if (active) selected - tab else selected + tab) },
                    enabled = active || selected.size < 3)
                Text(tab.title, Modifier.weight(1f))
                if (active && index > 0) TextButton({ move(index - 1) }) { Text("Выше") }
                if (active && index < selected.lastIndex) TextButton({ move(index + 1) }) { Text("Ниже") }
            }
        }
    }
    TextButton({ change(null) }) { Text("Вернуть исходные вкладки") }
}
