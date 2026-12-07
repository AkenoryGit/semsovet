package com.akenory.semsovet.server

import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.testing.testApplication
import kotlin.test.Test
import kotlin.test.assertEquals

/** `/health`: по нему выкладка оставляет новую версию или откатывает её. */
class HealthTest {

    @Test
    fun okWithVersionAndSchema() = testApplication {
        val database = Database.connect(TestDb.fresh())
        application { semsovet(database, version = "0.1.77") }
        val response = client.get("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("ok\nверсия 0.1.77\nсхема 1\n", response.bodyAsText())
    }

    @Test
    fun headAnswersLikeGetWithoutBody() = testApplication {
        // UptimeRobot проверяет /health запросом HEAD (07.12.2026 без него было 405 Method Not Allowed).
        val database = Database.connect(TestDb.fresh())
        application { semsovet(database, version = "0.1.77") }
        val response = client.head("/health")
        assertEquals(HttpStatusCode.OK, response.status)
        assertEquals("", response.bodyAsText())
    }

    @Test
    fun unavailableWhenDatabaseIsGone() = testApplication {
        val database = Database.connect(TestDb.fresh())
        application { semsovet(database, version = "0.1.77") }
        database.close()
        val response = client.get("/health")
        assertEquals(HttpStatusCode.ServiceUnavailable, response.status)
        assertEquals("база не отвечает\nверсия 0.1.77\n", response.bodyAsText())
    }

    @Test
    fun unknownAddressIsNotFound() = testApplication {
        val database = Database.connect(TestDb.fresh())
        application { semsovet(database) }
        assertEquals(HttpStatusCode.NotFound, client.get("/").status)
    }
}
