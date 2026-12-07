package com.akenory.semsovet.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.AppMark
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch

/** Где взять новую версию: APK — со страницы сборок на GitHub, iPhone — в TestFlight (architecture.md п. 8). */
fun updateHint(platform: Platform): String = when (platform) {
    Platform.ANDROID -> "Новый APK — в «Последней сборке» Семсовета на GitHub."
    Platform.IOS -> "Новая версия — в приложении TestFlight."
}

/**
 * «Обновите Семсовет» (426 от сервера): текст сервера, где взять новую версию, «Проверить снова». Вход и данные
 * телефона не трогаются — после обновления всё на месте.
 */
@Composable
fun UpdateScreen(message: String, platform: Platform, session: Session) {
    val colors = SemsovetTheme.colors
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Box(
        Modifier.fillMaxSize().background(colors.paper).windowInsetsPadding(WindowInsets.safeDrawing).verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.widthIn(max = 420.dp).fillMaxWidth().padding(Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.l),
        ) {
            AppMark(88.dp)
            Text("Обновите Семсовет", style = SemsovetTheme.type.headlineMedium, color = colors.ink, textAlign = TextAlign.Center)
            Text(message, style = SemsovetTheme.type.bodyLarge, color = colors.ink, textAlign = TextAlign.Center)
            Text(updateHint(platform), style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted, textAlign = TextAlign.Center)
            MainButton(
                if (busy) "Проверяем…" else "Проверить снова",
                onClick = {
                    busy = true
                    scope.launch {
                        session.refresh()
                        busy = false
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(top = Spacing.s),
                busy = busy,
            )
        }
    }
}
