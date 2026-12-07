package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.wire.LinkPreview
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class LinkPreviewsTest {
    @Test
    fun onlyPublicAddresses() {
        assertEquals("www.ozon.ru", assertNotNull(LinkPreviews.target("https://www.ozon.ru/product/pled-123/?at=1")).host)
        assertNotNull(LinkPreviews.target("http://shop.example.com:443/a"))
        assertNotNull(LinkPreviews.target("https://8.8.8.8/x"))
        listOf(
            "ftp://ozon.ru/x", "ozon.ru/x", "javascript:alert(1)", "https://localhost/x", "https://api.localhost/",
            "http://127.0.0.1:8100/health", "http://10.0.0.5/", "http://192.168.1.1/", "http://172.20.0.1/", "http://169.254.169.254/latest",
            "http://100.64.0.1/", "http://0.0.0.0/", "http://[::1]/", "http://2130706433/", "http://0x7f.1/", "http://printer.local/",
            "https://user:pass@ozon.ru/", "https://ozon.ru:8080/", "https://postgres/", "https://ozon .ru/",
        ).forEach { assertNull(LinkPreviews.target(it), it) }
    }

    @Test
    fun storePage() {
        val html = """
            <html><head><title>Не то</title>
            <meta property="og:title" content="Плед &laquo;Облако&raquo; 150&#215;200 &amp; подушка">
            <meta content='/images/pled.jpg' property='og:image'>
            <meta property="product:price:amount" content="3490.00">
            </head><body>…</body></html>
        """.trimIndent()
        assertEquals(
            LinkPreview("Плед «Облако» 150×200 & подушка", "https://shop.example.com/images/pled.jpg", 3490),
            LinkPreviews.parse(html, "https://shop.example.com/catalog/pled?id=1"),
        )
    }

    @Test
    fun titleFallbackAndLongTitles() {
        assertEquals(LinkPreview("Книга — купить"), LinkPreviews.parse("<title>\n  Книга — купить </title>", "https://a.example.com/"))
        val long = "Наушники ".repeat(20)
        val title = assertNotNull(LinkPreviews.parse("<meta name=\"twitter:title\" content=\"$long\">", "https://a.example.com/").title)
        assertEquals(Wishes.TITLE_MAX, title.length)
        assertEquals(LinkPreview(), LinkPreviews.parse("<meta property=\"og:image\" content=\"http://127.0.0.1/a.png\">", "https://a.example.com/"))
        assertEquals("https://cdn.example.com/a.png", LinkPreviews.parse("<meta property=\"og:image\" content=\"//cdn.example.com/a.png\">", "https://a.example.com/").image)
    }

    @Test
    fun sharedFromStore() {
        assertEquals(
            "https://ozon.ru/t/AbC12" to "Наушники Sony WH-1000XM5",
            LinkPreviews.shared("Наушники Sony WH-1000XM5 https://ozon.ru/t/AbC12"),
        )
        assertEquals("https://www.wildberries.ru/catalog/1/detail.aspx" to null, LinkPreviews.shared("https://www.wildberries.ru/catalog/1/detail.aspx"))
        assertEquals(null to "Плед серый", LinkPreviews.shared("  Плед   серый "))
    }
}
