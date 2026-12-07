package com.akenory.semsovet.server

import com.akenory.semsovet.core.gifts.LinkPreviews
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.core.wire.PreviewPaths
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.Charset
import java.time.Duration

/**
 * Превью ссылки (шаг 2.8, architecture.md п. 7): сервер открывает страницу магазина и берёт название, картинку
 * и цену. Ходит только наружу: адрес — по [LinkPreviews.target], имя хоста — только во внешние адреса (каждый
 * переход по редиректу проверяется заново), не больше [LinkPreviews.HTML_MAX] байт и [LinkPreviews.TIMEOUT_MS].
 * Ссылки в журнал не пишутся (журнал — без запроса после «?»).
 *
 * @param allowPrivate только для тестов: страница на своём компьютере.
 */
class Previewer(private val allowPrivate: Boolean = false) {
    private val client: HttpClient = HttpClient.newBuilder()
        .connectTimeout(Duration.ofMillis(LinkPreviews.TIMEOUT_MS))
        .followRedirects(HttpClient.Redirect.NEVER)
        .build()

    fun preview(url: String): LinkPreview {
        var current = url
        repeat(LinkPreviews.REDIRECTS_MAX + 1) {
            val target = allowed(current) ?: return LinkPreview()
            if (!allowPrivate && !leadsOutside(target.host)) return LinkPreview()
            val request = runCatching {
                HttpRequest.newBuilder(URI(target.url))
                    .timeout(Duration.ofMillis(LinkPreviews.TIMEOUT_MS))
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml")
                    .header("Accept-Language", "ru-RU,ru;q=0.9")
                    .GET()
                    .build()
            }.getOrElse { return LinkPreview() }
            val response = runCatching { client.send(request, HttpResponse.BodyHandlers.ofInputStream()) }.getOrElse { return LinkPreview() }
            response.body().use { body ->
                val status = response.statusCode()
                if (status in 300..399) {
                    val location = response.headers().firstValue("Location").orElse(null) ?: return LinkPreview()
                    current = runCatching { URI(target.url).resolve(location.trim()).toString() }.getOrElse { return LinkPreview() }
                    return@repeat
                }
                val type = response.headers().firstValue("Content-Type").orElse("")
                if (status !in 200..299 || !type.contains("html", ignoreCase = true)) return LinkPreview()
                val bytes = body.readNBytes(LinkPreviews.HTML_MAX)
                return LinkPreviews.parse(String(bytes, charset(type, bytes)), target.url)
            }
        }
        return LinkPreview()
    }

    private fun allowed(url: String): LinkPreviews.Target? =
        if (allowPrivate) runCatching { LinkPreviews.Target(url, URI(url).host) }.getOrNull() else LinkPreviews.target(url)

    companion object {
        private const val USER_AGENT = "Mozilla/5.0 (compatible; Semsovet link preview)"

        /** Все адреса имени — внешние: не свой компьютер, не локальная сеть, не служебные. */
        fun leadsOutside(host: String): Boolean {
            val addresses = runCatching { InetAddress.getAllByName(host) }.getOrElse { return false }
            return addresses.isNotEmpty() && addresses.all(::isOutside)
        }

        fun isOutside(address: InetAddress): Boolean = when (address) {
            is Inet4Address -> LinkPreviews.isPublic(address.address.map { it.toInt() and 0xFF })
            // IPv6 — только глобальные 2000::/3, без документационных 2001:db8::/32.
            is Inet6Address -> address.address.let { b ->
                (b[0].toInt() and 0xE0) == 0x20 && !(b[0].toInt() == 0x20 && b[1].toInt() == 0x01 && (b[2].toInt() and 0xFF) == 0x0D && (b[3].toInt() and 0xFF) == 0xB8)
            }
            else -> false
        }

        /** Кодировка: из заголовка, иначе из `<meta charset>`, иначе UTF-8. */
        private fun charset(type: String, bytes: ByteArray): Charset {
            val head = String(bytes, 0, minOf(bytes.size, 4096), Charsets.ISO_8859_1)
            val name = CHARSET.find(type)?.groupValues?.get(1) ?: CHARSET.find(head)?.groupValues?.get(1)
            return name?.let { runCatching { Charset.forName(it.trim('"', '\'')) }.getOrNull() } ?: Charsets.UTF_8
        }

        private val CHARSET = Regex("charset\\s*=\\s*[\"']?([A-Za-z0-9_-]+)", RegexOption.IGNORE_CASE)
    }
}

fun Route.linkPreview(s: Services) {
    get(PreviewPaths.PATH) {
        call.device(s)
        val url = call.request.queryParameters["url"].orEmpty()
        if (LinkPreviews.target(url) == null) throw Errors.badRequest("Эту ссылку не открыть")
        call.respond(withContext(Dispatchers.IO) { s.previewer.preview(url) })
    }
}
