package com.akenory.semsovet.core.sync

/**
 * Вид области (architecture.md п. 3.2). Область решает, на какие телефоны уходит запись: сервер отдаёт
 * телефону только области, которые человеку можно видеть.
 */
enum class ScopeKind(val prefix: String, val hasTarget: Boolean) {
    /** Семья, люди, роли, профили, размеры, даты, настройки. */
    FAMILY("family", false),

    /** Желания человека; цель — человек. */
    WISH("wish", true),

    /** Голоса, бронь, «скидываемся», комментарии, «куплено», тайные идеи для человека; цель — человек. */
    GIFT("gift", true),

    /** Товары списка покупок; цель — список. */
    SHOP("shop", true),

    /** Хотелки, меню, рецепты. */
    MENU("menu", false),

    /** Записи и файлы папки сейфа; цель — папка. */
    VAULT("vault", true),
}

/** Область записи: вид и цель (человек, список, папка). Строкой — `family`, `gift:anya`, `vault:passports`. */
data class Scope(val kind: ScopeKind, val target: String? = null) {
    init {
        require((target != null) == kind.hasTarget) { "У области ${kind.prefix} цель ${if (kind.hasTarget) "нужна" else "не нужна"}" }
        require(target == null || isValidId(target)) { "Неверная цель области: «$target»" }
    }

    val key: String get() = if (target == null) kind.prefix else "${kind.prefix}:$target"

    override fun toString(): String = key

    companion object {
        val Family = Scope(ScopeKind.FAMILY)
        val Menu = Scope(ScopeKind.MENU)

        fun wish(personId: String) = Scope(ScopeKind.WISH, personId)
        fun gift(personId: String) = Scope(ScopeKind.GIFT, personId)
        fun shop(listId: String) = Scope(ScopeKind.SHOP, listId)
        fun vault(folderId: String) = Scope(ScopeKind.VAULT, folderId)

        fun parse(key: String): Scope? {
            val prefix = key.substringBefore(':')
            val kind = ScopeKind.entries.firstOrNull { it.prefix == prefix } ?: return null
            val target = if (':' in key) key.substringAfter(':') else null
            return runCatching { Scope(kind, target) }.getOrNull()
        }

        /** Идентификатор записи, человека, списка или папки: буквы, цифры, «-» и «_», до 64 знаков. */
        fun isValidId(id: String): Boolean =
            id.length in 1..64 && id.all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }
    }
}
