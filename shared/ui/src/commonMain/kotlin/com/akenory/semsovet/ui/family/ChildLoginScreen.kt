package com.akenory.semsovet.ui.family

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.format.Waits
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Banner
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.QrImage
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * QR-код входа без почты (01-family п. 1.1): хранится над веткой «широкий / узкий» (в «Ещё»), чтобы сложение
 * Fold не заказывало новый код — новый заменяет прежний, и уже показанный перестал бы действовать.
 */
class ChildLoginHolder(private val session: Session, private val scope: CoroutineScope) {
    var personId: String? by mutableStateOf(null)
        private set
    var code: ChildLoginCode? by mutableStateOf(null)
        private set
    var error: String? by mutableStateOf(null)
        private set
    var busy by mutableStateOf(false)
        private set

    /** Код для [id]; для того же человека — уже полученный, пока [fresh] = false. */
    fun load(id: String, fresh: Boolean = false) {
        if (busy || (!fresh && personId == id && code != null)) return
        if (fresh || personId != id) code = null
        personId = id
        busy = true
        error = null
        scope.launch {
            when (val r = session.family.childLogin(id)) {
                is Outcome.Ok -> code = r.value
                is Outcome.Failed -> error = r.message
            }
            busy = false
        }
    }
}

/**
 * «Вход Тёмы» («Семья → Тёма → Войти на его телефоне»): QR-код на 10 минут с отсчётом, как войти, и что
 * почта не нужна. Код устарел — «Новый код».
 */
@Composable
fun ChildLoginScreen(holder: ChildLoginHolder, state: FamilyState?, personId: String, onBack: (() -> Unit)?, clock: () -> Long) {
    val colors = SemsovetTheme.colors
    val name = state?.family?.members?.firstOrNull { it.id == personId }?.name.orEmpty()
    LaunchedEffect(personId) { holder.load(personId) }
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(holder.code) {
        while (true) {
            now = clock()
            delay(1_000)
        }
    }
    Column(Modifier.fillMaxSize()) {
        BackTopBar("Вход: $name", onBack)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = Spacing.s),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            holder.error?.let { Text(it, style = SemsovetTheme.type.bodyMedium, color = colors.kumachText) }
            val code = holder.code
            val left = code?.let { ((it.expiresAt - now + 999) / 1000).toInt() } ?: 0
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (code != null && left > 0) {
                    QrImage(code.link, 220.dp, "QR-код для входа: $name")
                    Text("Код действует ещё ${Waits.clock(left)}", style = SemsovetTheme.type.titleSmall, color = colors.pineText)
                } else if (code != null) {
                    Text("Код устарел", style = SemsovetTheme.type.titleMedium, color = colors.ink)
                    MainButton("Новый код", onClick = { holder.load(personId, fresh = true) }, busy = holder.busy)
                } else if (holder.error == null) {
                    Text("Готовим код…", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
                }
            }
            listOf(
                "Откройте Семсовет на телефоне, где войдёт $name.",
                "Нажмите «Войти по QR-коду».",
                "Наведите камеру на этот код.",
            ).forEachIndexed { i, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.m), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(28.dp).clip(CircleShape).background(colors.sunken), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", style = SemsovetTheme.type.titleSmall, color = colors.ink, textAlign = TextAlign.Center)
                    }
                    Text(step, modifier = Modifier.padding(top = 2.dp), style = SemsovetTheme.type.bodyLarge, color = colors.ink)
                }
            }
            Banner("Почта не нужна. Код одноразовый: войти по нему можно только на одном телефоне.")
        }
    }
}
