package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.wire.LinkPreview

/**
 * Превью ссылки и «Поделиться» (02-gifts п. 2.2, шаг 2.8). Сервер ходит только по [target]: http и https, имя
 * хоста, обычный порт, без внутренних имён и адресов (сервер ещё проверяет, куда имя ведёт). Из страницы
 * берутся `og:title`, `og:image`, цена `product:price:amount` — их отдают почти все магазины.
 */
object LinkPreviews {
    /** Сколько страницы читать: метки — в начале, в `<head>`. */
    const val HTML_MAX = 512 * 1024
    const val REDIRECTS_MAX = 3
    const val TIMEOUT_MS = 5_000L

    /** Картинку телефон скачивает сам и сжимает, как фото. */
    const val IMAGE_MAX = 10 * 1024 * 1024

    data class Target(val url: String, val host: String)

    /** Куда серверу можно сходить; null — нельзя. */
    fun target(text: String): Target? {
        val url = text.trim()
        val scheme = url.substringBefore("://", "").lowercase()
        if (scheme != "http" && scheme != "https") return null
        val authority = url.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        if (authority.isEmpty() || '@' in authority || '[' in authority || url.any { it.isWhitespace() }) return null
        val port = authority.substringAfter(':', "")
        if (port.isNotEmpty() && port != "80" && port != "443") return null
        val host = authority.substringBefore(':').lowercase().trimEnd('.')
        if (!host.all { it.isLetterOrDigit() || it == '.' || it == '-' } || '.' !in host || ".." in host) return null
        if (INTERNAL.any { host == it || host.endsWith(".$it") }) return null
        // Последняя часть из цифр — это адрес, а не имя: только обычный внешний IPv4.
        if (host.substringAfterLast('.').all(Char::isDigit)) {
            val parts = host.split('.').map { it.toIntOrNull() ?: -1 }
            if (parts.size != 4 || parts.any { it !in 0..255 } || !isPublic(parts)) return null
        }
        return Target(url, host)
    }

    /** Внешний ли IPv4 [a, b, c, d]: не свой, не частный, не служебный. */
    fun isPublic(ip: List<Int>): Boolean {
        val (a, b, c) = ip
        return when {
            a == 0 || a == 10 || a == 127 || a >= 224 -> false
            a == 100 && b in 64..127 -> false
            a == 169 && b == 254 -> false
            a == 172 && b in 16..31 -> false
            a == 192 && b == 168 -> false
            a == 192 && b == 0 && c in 0..2 -> false
            a == 198 && b in 18..19 -> false
            else -> true
        }
    }

    /** Что есть на странице [url]. */
    fun parse(html: String, url: String): LinkPreview {
        val metas = META.findAll(html).map { attrs(it.value) }.toList()
        fun meta(vararg names: String): String? = names.firstNotNullOfOrNull { name ->
            metas.firstOrNull { (it["property"] ?: it["name"] ?: it["itemprop"])?.lowercase() == name }?.get("content")?.let(::clean)?.ifEmpty { null }
        }
        val title = meta("og:title", "twitter:title") ?: TITLE.find(html)?.groupValues?.get(1)?.let(::clean)?.ifEmpty { null }
        val image = meta("og:image:secure_url", "og:image", "og:image:url", "twitter:image")?.let { absolute(it, url) }?.takeIf { target(it) != null }
        val price = meta("product:price:amount", "og:price:amount", "price")?.let(::price)
        return LinkPreview(title?.let(::cut), image, price)
    }

    /** «Поделиться» из магазина: первая ссылка в тексте и остальное — подсказка для названия, если магазин его не отдаст. */
    fun shared(text: String): Pair<String?, String?> {
        val link = LINK.find(text)?.value?.trimEnd('.', ',', ')', '»', '"', '\'')
        val rest = clean(if (link != null) text.replace(link, " ") else text).trim(':', '-', '—', ' ')
        return link to rest.ifEmpty { null }?.let(::cut)
    }

    private fun cut(text: String): String = if (text.length <= Wishes.TITLE_MAX) text else text.take(Wishes.TITLE_MAX - 1).trimEnd() + "…"

    private fun price(text: String): Long? =
        text.filterNot { it == ' ' || it == '\u00A0' || it == '\u2009' }.substringBefore('.').substringBefore(',').toLongOrNull()?.takeIf { it in 1..100_000_000 }

    private fun absolute(link: String, base: String): String {
        val scheme = base.substringBefore("://")
        val origin = scheme + "://" + base.substringAfter("://").substringBefore('/').substringBefore('?').substringBefore('#')
        return when {
            link.startsWith("http://") || link.startsWith("https://") -> link
            link.startsWith("//") -> "$scheme:$link"
            link.startsWith("/") -> origin + link
            else -> base.substringBefore('?').substringBefore('#').substringBeforeLast('/') + "/" + link
        }
    }

    private fun attrs(tag: String): Map<String, String> =
        ATTR.findAll(tag).associate { it.groupValues[1].lowercase() to it.groupValues[3].ifEmpty { it.groupValues[4] } }

    /** Сущности HTML и лишние пробелы. */
    fun clean(text: String): String = ENTITY.replace(text) { m ->
        val name = m.groupValues[1]
        when {
            name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::char)
            name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::char)
            else -> NAMED[name]
        } ?: m.value
    }.replace(SPACES, " ").trim()

    private fun char(code: Int): String? = when {
        code in 1..0xFFFF -> code.toChar().toString()
        code in 0x10000..0x10FFFF -> (code - 0x10000).let { charArrayOf((0xD800 + (it shr 10)).toChar(), (0xDC00 + (it and 0x3FF)).toChar()).concatToString() }
        else -> null
    }

    private val INTERNAL = listOf("localhost", "local", "internal", "lan", "home.arpa", "intranet", "corp")
    private val META = Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE)
    private val ATTR = Regex("([a-zA-Z:_-]+)\\s*=\\s*(\"([^\"]*)\"|'([^']*)')")
    private val TITLE = Regex("<title[^>]*>([^<]*)</title>", RegexOption.IGNORE_CASE)
    private val LINK = Regex("https?://\\S+")
    private val ENTITY = Regex("&(#[xX]?[0-9a-fA-F]+|[a-zA-Z]+);")
    private val SPACES = Regex("\\s+")
    private val NAMED = mapOf("amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ", "laquo" to "«", "raquo" to "»", "mdash" to "—", "ndash" to "–", "hellip" to "…")
}
