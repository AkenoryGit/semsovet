package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.core.wire.PreviewPaths
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import java.net.InetAddress
import java.net.InetSocketAddress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Превью ссылки (шаг 2.8): страница магазина через редирект, пределы, только внешние адреса. */
class LinkPreviewTest {
    private fun shop(test: (String) -> Unit) {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        fun HttpExchange.send(status: Int, type: String, body: ByteArray) {
            responseHeaders.add("Content-Type", type)
            sendResponseHeaders(status, body.size.toLong())
            responseBody.use { it.write(body) }
        }
        server.createContext("/t/abc") { it.responseHeaders.add("Location", "/product/pled"); it.sendResponseHeaders(302, -1); it.close() }
        server.createContext("/loop") { it.responseHeaders.add("Location", "/loop"); it.sendResponseHeaders(302, -1); it.close() }
        server.createContext("/product/pled") { it.send(200, "text/html; charset=utf-8", PAGE.toByteArray()) }
        server.createContext("/cp1251") { it.send(200, "text/html", "<meta charset=\"windows-1251\"><title>Плед</title>".toByteArray(charset("windows-1251"))) }
        server.createContext("/photo.jpg") { it.send(200, "image/jpeg", ByteArray(10)) }
        server.createContext("/huge") { it.send(200, "text/html", ("<p>" + "x".repeat(600_000) + "</p><title>Поздно</title>").toByteArray()) }
        server.start()
        try {
            test("http://127.0.0.1:${server.address.port}")
        } finally {
            server.stop(0)
        }
    }

    @Test
    fun storePageThroughRedirect() = shop { base ->
        val previewer = Previewer(allowPrivate = true)
        assertEquals(LinkPreview("Плед «Облако»", "https://cdn.example.com/pled.jpg", 3490), previewer.preview("$base/t/abc"))
        assertEquals(LinkPreview("Плед"), previewer.preview("$base/cp1251"))
        assertEquals(LinkPreview(), previewer.preview("$base/loop"), "редиректов не больше трёх")
        assertEquals(LinkPreview(), previewer.preview("$base/photo.jpg"), "не страница")
        assertEquals(LinkPreview(), previewer.preview("$base/huge"), "дальше 512 КБ не читаем")
        assertEquals(LinkPreview(), previewer.preview("$base/nothing"))
        // Без разрешения для тестов — к своему компьютеру не ходит.
        assertEquals(LinkPreview(), Previewer().preview("$base/t/abc"))
    }

    @Test
    fun onlyOutsideAddresses() {
        assertTrue(Previewer.isOutside(InetAddress.getByName("8.8.8.8")))
        assertTrue(Previewer.isOutside(InetAddress.getByName("2a00:1450:4010::64")))
        listOf("127.0.0.1", "10.1.2.3", "192.168.0.10", "169.254.169.254", "::1", "fd12::1", "fe80::1", "::ffff:127.0.0.1", "2001:db8::1")
            .forEach { assertFalse(Previewer.isOutside(InetAddress.getByName(it)), it) }
        assertFalse(Previewer.leadsOutside("localhost"))
    }

    @Test
    fun routeNeedsSignInAndOutsideLink() = testApplication {
        val database = Database.connect(TestDb.fresh())
        val services = Services(database)
        application { semsovet(services, version = "0.1.77") }
        val token = database.txBlocking {
            services.accounts.signIn(it, "pasha@example.com", ClientInfo(Platform.ANDROID, AppVersion(0, 1, 77)), "Samsung SM-F976B")
        }.token
        val http = createClient { }
        suspend fun ask(url: String, signed: Boolean = true) = http.get(PreviewPaths.PATH) {
            header(ClientInfo.HEADER, "android/0.1.77")
            if (signed) bearerAuth(token)
            parameter("url", url)
        }
        assertEquals(HttpStatusCode.Unauthorized, ask("https://shop.example.com/a", signed = false).status)
        assertEquals(HttpStatusCode.BadRequest, ask("http://127.0.0.1:8100/health").status)
        assertEquals(HttpStatusCode.BadRequest, ask("file:///etc/passwd").status)
    }

    private companion object {
        val PAGE = """
            <html><head>
            <meta property="og:title" content="Плед &laquo;Облако&raquo;">
            <meta property="og:image" content="https://cdn.example.com/pled.jpg">
            <meta property="product:price:amount" content="3490">
            </head></html>
        """.trimIndent()
    }
}
