package com.akenory.semsovet.ui.login

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.akenory.semsovet.core.account.LoginCodes
import com.akenory.semsovet.core.account.LoginTexts
import com.akenory.semsovet.core.format.Waits
import com.akenory.semsovet.core.layout.Layout
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.AppMark
import com.akenory.semsovet.ui.components.BackHandlerFn
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.EmailField
import com.akenory.semsovet.ui.components.InfoSheet
import com.akenory.semsovet.ui.components.LocalLinks
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.Wordmark
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val EMAIL_TAG = "login-email"
const val CODE_TAG = "login-code"
const val LOGIN_WIDE_TAG = "login-wide"

private const val TAGLINE = "Подарки, покупки, меню и документы — для всей семьи"

/**
 * Вход (01-family п. 1.1, макеты 0.4): почта → код из письма, 6 клеток, вход сам после шестой цифры.
 * На разложенном Fold — знак слева, форма справа. «Войти по QR-коду» — с шагом 1.8.
 *
 * Всё, что должно пережить сложение Fold и пересоздание окна (почта, шаг, сроки), объявлено здесь, над веткой
 * «широкий / узкий». Системная «Назад» с экрана кода возвращает к почте.
 *
 * @param clock часы телефона, миллисекунды UTC: по ним отсчёт «Отправить снова через 0:42» — верный и после
 *   того, как человек сходил в почту за кодом.
 */
@Composable
fun LoginFlow(session: Session, backHandler: BackHandlerFn, clock: () -> Long) {
    var email by rememberSaveable { mutableStateOf("") }
    var sentTo by rememberSaveable { mutableStateOf<String?>(null) }
    var validMinutes by rememberSaveable { mutableIntStateOf(LoginCodes.VALID_MINUTES) }
    var code by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var errorCode by rememberSaveable { mutableStateOf<String?>(null) }
    // Когда можно просить код снова: после письма — через resendSeconds, после «слишком часто» — через retryAfter.
    var resendAt by rememberSaveable { mutableLongStateOf(0L) }
    var tooManyUntil by rememberSaveable { mutableLongStateOf(0L) }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun fail(code: String?, message: String?) {
        errorCode = code
        error = message
    }

    fun request(address: String) {
        if (busy) return
        busy = true
        fail(null, null)
        scope.launch {
            when (val r = session.requestCode(address)) {
                is Outcome.Ok -> {
                    sentTo = r.value.email
                    validMinutes = r.value.validMinutes
                    resendAt = clock() + r.value.resendSeconds * 1000L
                    code = ""
                }
                is Outcome.Failed -> {
                    if (r.code == ErrorCodes.TOO_MANY) tooManyUntil = clock() + (r.retryAfter ?: LoginTexts.RESEND_SECONDS) * 1000L
                    fail(r.code, r.message)
                }
            }
            busy = false
        }
    }

    fun verify(digits: String) {
        val to = sentTo ?: return
        if (busy) return
        busy = true
        fail(null, null)
        scope.launch {
            val r = session.verify(to, digits)
            if (r is Outcome.Failed) {
                fail(r.code, r.message)
                code = ""
            }
            busy = false
        }
    }

    fun changeEmail() {
        sentTo = null
        code = ""
        fail(null, null)
    }

    val onCode = sentTo != null
    backHandler(onCode) { changeEmail() }

    // Секунды до «Отправить снова» и до конца «слишком часто»: тикают, пока не дойдут до нуля.
    var now by remember { mutableLongStateOf(clock()) }
    LaunchedEffect(resendAt, tooManyUntil) {
        now = clock()
        while (now < maxOf(resendAt, tooManyUntil)) {
            delay(1000)
            now = clock()
        }
    }
    fun secondsTo(at: Long) = ((at - now + 999) / 1000).toInt().coerceAtLeast(0)
    val tooManySeconds = secondsTo(tooManyUntil)
    // «Слишком часто» — с живым отсчётом, а не застывшими «42 секундами»; срок вышел — ошибки нет.
    val shownError = if (errorCode == ErrorCodes.TOO_MANY) {
        if (tooManySeconds > 0) "Слишком часто — попробуйте через ${Waits.text(tooManySeconds)}" else null
    } else {
        error
    }

    val emailForm: @Composable ColumnScope.() -> Unit = {
        EmailForm(email, { email = it; fail(null, null) }, shownError, busy) { request(email) }
    }
    val codeForm: @Composable ColumnScope.() -> Unit = {
        CodeForm(
            sentTo = sentTo.orEmpty(),
            validMinutes = validMinutes,
            code = code,
            onCode = { typed ->
                val digits = LoginCodes.clean(typed)
                code = digits
                if (digits.isNotEmpty() && errorCode != ErrorCodes.TOO_MANY) fail(null, null)
                if (LoginCodes.isComplete(digits)) verify(digits)
            },
            error = shownError,
            busy = busy,
            waitSeconds = maxOf(secondsTo(resendAt), tooManySeconds),
            onResend = { request(sentTo.orEmpty()) },
            onChangeEmail = ::changeEmail,
        )
    }

    BoxWithConstraints(Modifier.fillMaxSize().background(SemsovetTheme.colors.paper)) {
        if (Layout.isWide(maxWidth.value)) {
            WideLogin(title = if (onCode) "Код из письма" else "Вход", form = if (onCode) codeForm else emailForm)
        } else if (onCode) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                BackTopBar("Код из письма", onBack = ::changeEmail)
                Column(
                    Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.xl, vertical = Spacing.l),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) { codeForm() }
            }
        } else {
            Column(
                Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .verticalScroll(rememberScrollState())
                    .padding(start = Spacing.xl, end = Spacing.xl, top = 64.dp, bottom = Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                Brand(markSize = 88, wordSize = 30, taglineSize = 17, modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp))
                emailForm()
            }
        }
    }
}

/** Знак, «СЕМСОВЕТ» и подпись. */
@Composable
private fun Brand(markSize: Int, wordSize: Int, taglineSize: Int, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        AppMark(markSize.dp)
        Wordmark(wordSize.sp)
        Text(
            TAGLINE,
            modifier = Modifier.widthIn(max = if (taglineSize > 17) 340.dp else 300.dp),
            style = SemsovetTheme.type.bodyLarge.copy(fontSize = taglineSize.sp, lineHeight = (taglineSize + 7).sp),
            color = SemsovetTheme.colors.inkMuted,
            textAlign = TextAlign.Center,
        )
    }
}

/** Разложенный Fold (макет 16): знак слева, форма в карточке справа. */
@Composable
private fun WideLogin(title: String, form: @Composable ColumnScope.() -> Unit) {
    Row(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing).testTag(LOGIN_WIDE_TAG)) {
        Box(Modifier.weight(1f).fillMaxHeight().padding(horizontal = 40.dp), contentAlignment = Alignment.Center) {
            Brand(markSize = 120, wordSize = 38, taglineSize = 18)
        }
        Box(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()).padding(40.dp), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .widthIn(max = 380.dp)
                    .fillMaxWidth()
                    .background(SemsovetTheme.colors.tile, RoundedCornerShape(28.dp))
                    .padding(32.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                Text(title, style = SemsovetTheme.type.headlineMedium, color = SemsovetTheme.colors.ink)
                form()
            }
        }
    }
}

/**
 * Почта, «Получить код», «Пароля нет — пришлём код из 6 цифр» и «Войти по QR-коду» (шаг 1.8б): одна камера и
 * для кода ребёнка, и для приглашения, показанного с экрана другого телефона. Что отсканировали — разбирает
 * `LinkOpener`.
 */
@Composable
private fun EmailForm(email: String, onEmail: (String) -> Unit, error: String?, busy: Boolean, onSubmit: () -> Unit) {
    val phone = LocalPhone.current
    val links = LocalLinks.current
    val sheets = LocalSheets.current
    EmailField(email, onEmail, onDone = onSubmit, error = error, tag = EMAIL_TAG)
    MainButton(if (busy) "Отправляем…" else "Получить код", onClick = onSubmit, modifier = Modifier.fillMaxWidth(), busy = busy)
    Text(
        "Пароля нет — пришлём код из ${LoginCodes.LENGTH} цифр",
        modifier = Modifier.fillMaxWidth(),
        style = SemsovetTheme.type.bodySmall,
        color = SemsovetTheme.colors.inkMuted,
        textAlign = TextAlign.Center,
    )
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        TextAction("Войти по QR-коду", onClick = {
            phone.scanQr(onFound = links::open, onFail = { sheets.show { InfoSheet("Камера не открылась", it) } })
        })
    }
}

/** Экран кода (макет 2): письмо, 6 клеток, «Отправить снова через 0:42», «Изменить почту». */
@Composable
private fun CodeForm(
    sentTo: String,
    validMinutes: Int,
    code: String,
    onCode: (String) -> Unit,
    error: String?,
    busy: Boolean,
    waitSeconds: Int,
    onResend: () -> Unit,
    onChangeEmail: () -> Unit,
) {
    val colors = SemsovetTheme.colors
    Text(
        buildAnnotatedString {
            append("Отправили письмо на ")
            withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) { append(sentTo) }
            append(". ")
            append(LoginTexts.validFor(validMinutes))
        },
        style = SemsovetTheme.type.bodyLarge,
        color = colors.ink,
    )
    CodeCells(code, onCode, error != null)
    val hint = when {
        error != null -> error
        busy -> "Проверяем код…"
        else -> "Вход сразу после шестой цифры — кнопку нажимать не нужно."
    }
    Text(hint, style = SemsovetTheme.type.bodyMedium, color = if (error != null) colors.kumachText else colors.inkMuted)
    Column(Modifier.offset(x = (-12).dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (waitSeconds > 0) {
            Text(
                LoginTexts.resend(waitSeconds),
                modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = Spacing.m).padding(top = 14.dp),
                style = SemsovetTheme.type.labelLarge.copy(fontWeight = FontWeight.Medium),
                color = colors.inkMuted,
            )
        } else {
            TextAction(LoginTexts.resend(0), onClick = onResend)
        }
        TextAction("Изменить почту", onClick = onChangeEmail)
    }
}

/**
 * Шесть клеток кода: невидимое поле цифр и клетки поверх. Вставка «481 516» из письма — тоже шесть цифр.
 * Клавиатура открывается сразу.
 */
@Composable
private fun CodeCells(code: String, onCode: (String) -> Unit, error: Boolean) {
    val colors = SemsovetTheme.colors
    val focus = remember { FocusRequester() }
    var focused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    BasicTextField(
        value = code,
        onValueChange = onCode,
        modifier = Modifier
            .widthIn(max = 386.dp)
            .fillMaxWidth()
            .focusRequester(focus)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = "Код из ${LoginCodes.LENGTH} цифр" }
            .testTag(CODE_TAG),
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        decorationBox = {
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
                repeat(LoginCodes.LENGTH) { i ->
                    val active = focused && (i == code.length || (i == LoginCodes.LENGTH - 1 && code.length == LoginCodes.LENGTH))
                    val (width, color) = when {
                        error -> 2.dp to colors.kumachText
                        active -> 2.dp to colors.kumach
                        else -> 1.5.dp to colors.outline
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .height(64.dp)
                            .background(colors.tile, Corners.field)
                            .border(width, color, Corners.field),
                        contentAlignment = Alignment.Center,
                    ) {
                        val digit = code.getOrNull(i)
                        if (digit != null) {
                            Text(digit.toString(), style = SemsovetTheme.type.titleLarge.copy(fontSize = 26.sp, lineHeight = 32.sp), color = colors.ink)
                        } else if (active) {
                            Spacer(Modifier.width(2.dp).height(26.dp).background(colors.kumach))
                        }
                    }
                }
            }
        },
    )
}
