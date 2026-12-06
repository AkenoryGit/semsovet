package com.akenory.semsovet.server

/**
 * Настройки сервера — из переменных окружения (architecture.md п. 6). На VPS их задаёт файл окружения службы
 * `/etc/semsovet/semsovet.env` с правами только для неё; его пишет выкладка (шаг 1.6). Почта, пуши и прочее
 * добавят шаги, которым они нужны.
 */
data class ServerConfig(
    /** Адрес базы, например `jdbc:postgresql://127.0.0.1:5432/semsovet`. */
    val dbUrl: String,
    val dbUser: String,
    val dbPassword: String,
    /** Сервер слушает только сам VPS: снаружи к нему ходит Caddy. */
    val host: String = DEFAULT_HOST,
    /** Свой порт: Планово и Персоналка заняли другие. */
    val port: Int = DEFAULT_PORT,
) {
    companion object {
        const val DEFAULT_HOST = "127.0.0.1"
        const val DEFAULT_PORT = 8100

        /** Все ошибки сразу, а не по одной: на сервере каждый запуск — это перезапуск службы. */
        fun fromEnv(env: Map<String, String> = System.getenv()): ServerConfig {
            fun value(name: String) = env[name]?.trim()?.takeIf { it.isNotEmpty() }
            val problems = mutableListOf<String>()
            val required = listOf(DB_URL, DB_USER, DB_PASSWORD).filter { value(it) == null }
            if (required.isNotEmpty()) problems += "не заданы ${required.joinToString(", ")}"
            val dbUrl = value(DB_URL)
            if (dbUrl != null && !dbUrl.startsWith("jdbc:postgresql://")) problems += "$DB_URL должен начинаться с jdbc:postgresql://"
            val port = value(PORT)?.let { text ->
                text.toIntOrNull()?.takeIf { it in 1..65535 } ?: run {
                    problems += "$PORT — не номер порта: $text"
                    null
                }
            }
            if (problems.isNotEmpty()) throw IllegalArgumentException("Настройки сервера: ${problems.joinToString("; ")}")
            return ServerConfig(
                dbUrl = dbUrl!!,
                dbUser = value(DB_USER)!!,
                dbPassword = value(DB_PASSWORD)!!,
                host = value(HOST) ?: DEFAULT_HOST,
                port = port ?: DEFAULT_PORT,
            )
        }

        const val DB_URL = "SEMSOVET_DB_URL"
        const val DB_USER = "SEMSOVET_DB_USER"
        const val DB_PASSWORD = "SEMSOVET_DB_PASSWORD"
        const val HOST = "SEMSOVET_HOST"
        const val PORT = "SEMSOVET_PORT"
    }

    /** Без пароля: строка попадает в журнал службы. */
    override fun toString() = "ServerConfig(db=$dbUrl, user=$dbUser, $host:$port)"
}
