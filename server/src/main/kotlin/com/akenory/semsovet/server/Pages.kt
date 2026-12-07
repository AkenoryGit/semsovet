package com.akenory.semsovet.server

import com.akenory.semsovet.core.family.FamilyLink
import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.Links
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.response.header
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get

/** APK из `main` — релиз «Последняя сборка» (architecture.md п. 8). */
const val APK_URL = "https://github.com/AkenoryGit/semsovet/releases/download/latest-build/semsovet.apk"

/** TestFlight в App Store: сам Семсовет приходит через него, когда взрослый добавит человека в группу «Семья». */
const val TESTFLIGHT_URL = "https://apps.apple.com/app/testflight/id899247664"

/**
 * Страницы по ссылкам из приглашения и QR-кода (01-family п. 1.2): их открывает телефон без Семсовета —
 * камерой или из сообщения. `/i/<код>` — «Скачать Семсовет» и «Открыть в Семсовете»; `/q/<код>` — подсказка
 * для входа по QR. Действует ли код и что за семья, страница не говорит: ссылку открывают и роботы
 * мессенджеров для превью, а им незачем знать название семьи. Код в журнал службы не пишется (`Main.kt`).
 */
fun Route.pages() {
    get("/i/{code}") {
        val code = call.parameters["code"].orEmpty().lowercase()
        if (!Links.isCode(code)) return@get call.respondBroken()
        val body = """
            <h1>Вас зовут в Семсовет</h1>
            <p>Семейное приложение: подарки с тайными голосами, покупки, меню — всё для дома в одном.</p>
            <h2>1. Поставьте Семсовет</h2>
            <p><b>Android:</b> <a class="button" href="$APK_URL">Скачать для Android</a></p>
            <p class="note">Телефон спросит, можно ли ставить приложения из браузера, — разрешите.</p>
            <p><b>iPhone:</b> Семсовет приходит через <a href="$TESTFLIGHT_URL">TestFlight</a>. Поставьте TestFlight из App Store и попросите того, кто вас пригласил, добавить вас в группу «Семья».</p>
            <h2>2. Откройте приглашение</h2>
            <p><a class="button" href="${Links.inApp(FamilyLink.Invite(code))}">Открыть в Семсовете</a></p>
            <p class="note">Или в Семсовете нажмите «Войти по QR-коду» и наведите камеру на QR-код приглашения.</p>
            <p class="note">Приглашение одноразовое и действует ${FamilyRules.INVITE_DAYS} дней.</p>
        """.trimIndent()
        call.respondPage("Приглашение в Семсовет", body)
    }

    get("/q/{code}") {
        val code = call.parameters["code"].orEmpty().lowercase()
        if (!Links.isCode(code)) return@get call.respondBroken()
        val body = """
            <h1>Вход в Семсовет</h1>
            <p>Это код для входа без почты. Откройте Семсовет на телефоне, где хотите войти, нажмите «Войти по QR-коду» и наведите камеру на код.</p>
            <p><a class="button" href="${Links.inApp(FamilyLink.ChildLogin(code))}">Открыть в Семсовете</a></p>
            <p class="note">Код действует ${FamilyRules.CHILD_LOGIN_MINUTES} минут и подходит для одного телефона.</p>
        """.trimIndent()
        call.respondPage("Вход в Семсовет", body)
    }
}

private suspend fun ApplicationCall.respondBroken() =
    respondPage("Ссылка неполная", "<h1>Ссылка неполная</h1><p>Попросите прислать приглашение ещё раз.</p>", HttpStatusCode.NotFound)

private suspend fun ApplicationCall.respondPage(title: String, body: String, status: HttpStatusCode = HttpStatusCode.OK) {
    response.header(HttpHeaders.CacheControl, "no-store")
    respondText(page(title, body), ContentType.Text.Html.withParameter("charset", "utf-8"), status)
}

/** Лист в цветах Семсовета (`tokens.json`: Бумага, Плитка, Графит, Кумач), без внешних шрифтов и счётчиков. */
private fun page(title: String, body: String) = """
    <!doctype html>
    <html lang="ru"><head>
    <meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
    <meta name="robots" content="noindex"><meta name="referrer" content="no-referrer">
    <title>$title</title>
    <style>
      :root { --paper: #F6F1E7; --tile: #FFFDF8; --ink: #22201C; --muted: #696259; --kumach: #C8342B; --on-kumach: #FFFDF8; --link: #A32920; }
      @media (prefers-color-scheme: dark) { :root { --paper: #1A1816; --tile: #26231F; --ink: #F3ECE0; --muted: #B5AB9C; --kumach: #CC3A30; --on-kumach: #FFFFFF; --link: #F28D83; } }
      html, body { margin: 0; background: var(--paper); color: var(--ink); }
      body { font: 17px/1.5 system-ui, -apple-system, "Segoe UI", Roboto, sans-serif; }
      main { max-width: 520px; margin: 0 auto; padding: 40px 20px 48px; }
      .mark { font: 800 15px/1 system-ui, sans-serif; letter-spacing: 2px; margin-bottom: 24px; }
      .mark b { color: var(--kumach); }
      h1 { font-size: 26px; line-height: 1.25; margin: 0 0 12px; }
      h2 { font-size: 19px; margin: 28px 0 8px; }
      a { color: var(--link); }
      .button { display: inline-block; min-height: 48px; line-height: 48px; padding: 0 22px; border-radius: 24px; background: var(--kumach); color: var(--on-kumach); font-weight: 600; text-decoration: none; }
      .note { color: var(--muted); font-size: 15px; }
    </style></head>
    <body><main>
    <div class="mark"><b>СЕМ</b>СОВЕТ</div>
    $body
    </main></body></html>
""".trimIndent()
