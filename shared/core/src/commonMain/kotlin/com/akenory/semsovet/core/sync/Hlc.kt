package com.akenory.semsovet.core.sync

/**
 * Метка гибридных часов (HLC, architecture.md п. 3.3): время телефона в миллисекундах, счётчик правок
 * в одну миллисекунду и телефон, который сделал правку. Сравнивается по порядку: время, счётчик, телефон —
 * у двух разных правок метки никогда не равны, поэтому спор «чья правка новее» решается всегда одинаково.
 */
data class Hlc(val wallMs: Long, val counter: Int, val node: String) : Comparable<Hlc> {
    init {
        require(wallMs in 0..MAX_WALL_MS) { "Время метки вне диапазона: $wallMs" }
        require(counter in 0..MAX_COUNTER) { "Счётчик метки вне диапазона: $counter" }
        require(isValidNode(node)) { "Неверное имя телефона в метке: «$node»" }
    }

    override fun compareTo(other: Hlc): Int = compareValuesBy(this, other, Hlc::wallMs, Hlc::counter, Hlc::node)

    /**
     * Строка для базы и обмена, например `001765012345678:0000:pasha-fold`.
     * Строки сравниваются так же, как сами метки, — базы сортируют их без разбора.
     */
    fun encode(): String =
        wallMs.toString().padStart(WALL_DIGITS, '0') + ":" + counter.toString(36).padStart(COUNTER_DIGITS, '0') + ":" + node

    override fun toString(): String = encode()

    companion object {
        private const val WALL_DIGITS = 15
        private const val COUNTER_DIGITS = 4
        const val MAX_WALL_MS: Long = 999_999_999_999_999L
        const val MAX_COUNTER: Int = 36 * 36 * 36 * 36 - 1

        /** Имя телефона: буквы, цифры, «-» и «_», до 64 знаков. */
        fun isValidNode(node: String): Boolean =
            node.length in 1..64 && node.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }

        fun decode(text: String): Hlc? {
            val parts = text.split(':', limit = 3)
            if (parts.size != 3 || parts[0].length != WALL_DIGITS || parts[1].length != COUNTER_DIGITS) return null
            val wall = parts[0].toLongOrNull() ?: return null
            val counter = parts[1].toIntOrNull(36) ?: return null
            return runCatching { Hlc(wall, counter, parts[2]) }.getOrNull()
        }
    }
}

/**
 * Часы телефона для меток правок. [now] — время телефона в миллисекундах; [last] — последняя выданная
 * или увиденная метка (база хранит её, чтобы после перезапуска часы не пошли назад).
 *
 * Правило: метка новой правки больше всех меток, которые телефон уже видел. Поэтому правка, сделанная
 * после того, как телефон получил чужую, побеждает её, даже если часы этого телефона отстают.
 */
class HlcClock(private val node: String, private val now: () -> Long, last: Hlc? = null) {
    init {
        require(Hlc.isValidNode(node)) { "Неверное имя телефона: «$node»" }
    }

    var last: Hlc = last ?: Hlc(0, 0, node)
        private set

    /** Метка для новой правки на этом телефоне. */
    fun tick(): Hlc {
        val wall = maxOf(last.wallMs, now())
        val counter = if (wall == last.wallMs) last.counter + 1 else 0
        return stamp(wall, counter).also { last = it }
    }

    /**
     * Телефон увидел чужую правку: часы догоняют её метку. Защиты от «меток из будущего» здесь нет нарочно:
     * если часы этого телефона отстают, все чужие метки для него «из будущего», и без них его правки проигрывали бы.
     * Метки из далёкого будущего не пропускает сервер ([SyncRules.check], CLOCK_AHEAD) — до телефонов они не доходят.
     */
    fun receive(remote: Hlc) {
        val wall = maxOf(last.wallMs, remote.wallMs, now())
        val counter = when {
            wall == last.wallMs && wall == remote.wallMs -> maxOf(last.counter, remote.counter) + 1
            wall == last.wallMs -> last.counter + 1
            wall == remote.wallMs -> remote.counter + 1
            else -> 0
        }
        last = stamp(wall, counter)
    }

    /** Счётчик переполнился (больше полутора миллионов правок за миллисекунду) — следующая миллисекунда. */
    private fun stamp(wall: Long, counter: Int): Hlc =
        if (counter > Hlc.MAX_COUNTER) Hlc(wall + 1, 0, node) else Hlc(wall, counter, node)
}
