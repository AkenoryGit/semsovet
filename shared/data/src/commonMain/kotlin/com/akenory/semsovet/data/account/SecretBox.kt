package com.akenory.semsovet.data.account

/**
 * Защищённое хранилище строк телефона (01-family п. 1.1, как в Персоналке): на Android — шифр под ключом
 * Android Keystore (`KeystoreBox`), на iPhone — Связка ключей (`KeychainBox`). Здесь лежат токен и профиль
 * вошедшего — не в базе: стирание базы и вход не зависят друг от друга.
 */
interface SecretBox {
    /** Значение или null — нет, или не расшифровалось (тогда как будто нет). */
    fun read(name: String): String?

    /** null — стереть. */
    fun write(name: String, value: String?)
}

/** Хранилище в памяти — для тестов. */
class MemoryBox(vararg values: Pair<String, String>) : SecretBox {
    private val values = mutableMapOf(*values)

    override fun read(name: String): String? = values[name]

    override fun write(name: String, value: String?) {
        if (value == null) values.remove(name) else values[name] = value
    }
}
