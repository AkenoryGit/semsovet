package com.akenory.semsovet.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasText
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.account.MemoryBox
import com.akenory.semsovet.data.net.FakeFamily
import com.akenory.semsovet.data.net.FakeServer
import com.akenory.semsovet.data.net.familyFor
import com.akenory.semsovet.data.net.familyJson
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.IncomingLinks
import com.akenory.semsovet.ui.components.IncomingShares
import com.akenory.semsovet.ui.components.NoPhoneActions
import com.akenory.semsovet.data.net.phone
import com.akenory.semsovet.data.net.signedInBox
import com.akenory.semsovet.ui.components.BackHandlerFn
import kotlinx.datetime.TimeZone

/** Настоящие размеры окна Fold 8 (шаг 1.1): сложенный и разложенный. */
val Folded: Pair<Dp, Dp> = 444.dp to 701.dp
val Unfolded: Pair<Dp, Dp> = 870.dp to 657.dp

const val PASHA = "pasha@example.com"

/**
 * Телефон для тестов экранов: сервер в памяти ([FakeServer]) с теми же ответами, что настоящий, вошедший
 * Паша или ещё никто, системная «Назад» ([back]).
 */
class TestPhone(signedIn: Boolean = true, family: Boolean = true) {
    val server = FakeServer()
    val box: MemoryBox = if (signedIn) server.signedInBox(PASHA) else MemoryBox()

    /** Семья Паши («Семья Ивановых», он — владелец), если он вошёл и [family]; иначе — «Новая семья». */
    val home: FakeFamily? = if (signedIn && family) server.familyFor(PASHA) else null

    init {
        // Телефон уже знает свою семью, как после прошлого запуска: вкладки видны сразу.
        if (home != null) box.write(Session.FAMILY, server.familyJson(PASHA))
    }

    val session = server.phone(box)
    val back = TestBack()

    /** «Поделиться», «Скопировать» и камера: что отдали платформе, что «видит» камера. */
    val actions = NoPhoneActions()

    /** Ссылки, открытые в приложении (`semsovet://`) и отсканированные, — свои у каждого теста. */
    val links = IncomingLinks()
    val shares = IncomingShares()
}

/**
 * Системная «Назад», как у Android: срабатывает последний подключённый включённый обработчик.
 * [press] — нажать; false — обработчиков нет, Android закрыл бы приложение.
 */
class TestBack {
    private class Handler(val enabled: () -> Boolean, val onBack: () -> Unit)

    private val handlers = mutableListOf<Handler>()

    val fn: BackHandlerFn = { enabled, onBack -> Register(enabled, onBack) }

    @Composable
    private fun Register(enabled: Boolean, onBack: () -> Unit) {
        val on = rememberUpdatedState(enabled)
        val action = rememberUpdatedState(onBack)
        DisposableEffect(Unit) {
            val handler = Handler({ on.value }, { action.value() })
            handlers += handler
            onDispose { handlers -= handler }
        }
    }

    fun press(): Boolean {
        val handler = handlers.lastOrNull { it.enabled() } ?: return false
        handler.onBack()
        return true
    }
}

/**
 * Приложение на экране размера [size] (меняется — Fold сложили или разложили). Часы идут вместе с часами теста:
 * `mainClock.advanceTimeBy` двигает и отсчёт «Отправить снова». Пояс — UTC.
 */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.showApp(phone: TestPhone, size: () -> Pair<Dp, Dp> = { Folded }, dark: Boolean = false, platform: Platform = Platform.ANDROID) {
    val start = phone.server.now
    setContent {
        val (w, h) = size()
        Box(Modifier.requiredSize(w, h)) {
            SemsovetApp(
                session = phone.session,
                darkTheme = dark,
                platform = platform,
                backHandler = phone.back.fn,
                clock = { start + mainClock.currentTime },
                zone = TimeZone.UTC,
                phone = phone.actions,
                links = phone.links,
                shares = phone.shares,
            )
        }
    }
}

/** Дождаться текста: ответ сервера приходит не сразу (Ktor отвечает в своём потоке). */
@OptIn(ExperimentalTestApi::class)
fun ComposeUiTest.waitForText(text: String, substring: Boolean = false) {
    waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText(text, substring = substring)).fetchSemanticsNodes().isNotEmpty() }
}
