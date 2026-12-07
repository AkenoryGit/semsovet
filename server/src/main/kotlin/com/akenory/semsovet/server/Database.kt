package com.akenory.semsovet.server

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.ResultSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.flywaydb.core.Flyway

/**
 * База сервера (architecture.md п. 6): PostgreSQL 16, своя база и роль `semsovet` — Планово и Персоналку
 * сервер не трогает. Миграции Flyway — при каждом запуске, файлы `db/migration/V<N>__<что>.sql`.
 */
class Database(
    val dataSource: HikariDataSource,
    /** Версия схемы после миграций при запуске — её показывает /health. */
    val schemaVersion: String?,
) : AutoCloseable {

    /** База отвечает — для /health: выкладка по нему решает, оставить новую версию или откатить. */
    fun ping(): Boolean = runCatching {
        dataSource.connection.use { it.isValid(PING_SECONDS) }
    }.getOrDefault(false)

    override fun close() = dataSource.close()

    companion object {
        private const val PING_SECONDS = 2

        fun connect(config: ServerConfig): Database {
            val pool = HikariConfig().apply {
                jdbcUrl = config.dbUrl
                username = config.dbUser
                password = config.dbPassword
                // Одна семья: малого пула хватает, а память VPS общая с Планово и Персоналкой.
                maximumPoolSize = 5
                minimumIdle = 1
                connectionTimeout = 5_000
                poolName = "semsovet"
            }
            val dataSource = HikariDataSource(pool)
            try {
                val flyway = Flyway.configure()
                    .dataSource(dataSource)
                    .locations("classpath:db/migration")
                    .load()
                flyway.migrate()
                return Database(dataSource, flyway.info().current()?.version?.version)
            } catch (e: Exception) {
                dataSource.close()
                throw e
            }
        }
    }
}

// Запросы — обычный JDBC, как в Планово и Персоналке: их немного, и так видно, что именно уходит в базу.

/** Транзакция: либо целиком, либо ничего. JDBC блокирует поток — поэтому вне потоков сервера. */
suspend fun <T> Database.tx(block: (Connection) -> T): T = withContext(Dispatchers.IO) { txBlocking(block) }

/** То же без корутин — для тестов, которым нужны настоящие параллельные потоки. */
fun <T> Database.txBlocking(block: (Connection) -> T): T =
    dataSource.connection.use { c ->
        c.autoCommit = false
        try {
            val result = block(c)
            c.commit()
            result
        } catch (e: Throwable) {
            c.rollback()
            throw e
        } finally {
            c.autoCommit = true
        }
    }

/** Запрос с параметрами по порядку. */
fun Connection.prepare(sql: String, vararg params: Any?): PreparedStatement {
    val ps = prepareStatement(sql)
    params.forEachIndexed { i, p -> ps.setObject(i + 1, p) }
    return ps
}

/** Все строки ответа. */
fun <T> Connection.query(sql: String, vararg params: Any?, row: (ResultSet) -> T): List<T> =
    prepare(sql, *params).use { ps ->
        ps.executeQuery().use { rs ->
            val out = ArrayList<T>()
            while (rs.next()) out += row(rs)
            out
        }
    }

/** Первая строка ответа или null, если строк нет. */
fun <T> Connection.queryOne(sql: String, vararg params: Any?, row: (ResultSet) -> T): T? =
    prepare(sql, *params).use { ps ->
        ps.executeQuery().use { rs -> if (rs.next()) row(rs) else null }
    }

/** Изменение без ответа: число затронутых строк. */
fun Connection.update(sql: String, vararg params: Any?): Int = prepare(sql, *params).use { it.executeUpdate() }
