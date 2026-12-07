package com.akenory.semsovet.core.family

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Роль в семье (01-family п. 1.3). [wire] — как роль пишется в базе сервера и в JSON. */
@Serializable
enum class Role(val wire: String, val title: String) {
    /** Всё, что есть в семье; приглашает, меняет роли, ведёт списки ребёнка и профилей без телефона. */
    @SerialName("adult")
    ADULT("adult", "Взрослый"),

    /** Подарки, покупки, меню, папки сейфа, к которым дан доступ. */
    @SerialName("child")
    CHILD("child", "Ребёнок"),

    /** Только подарки: свой список, чужие списки, голоса и бронь. */
    @SerialName("relative")
    RELATIVE("relative", "Родственник"),
    ;

    companion object {
        fun of(text: String?): Role? = entries.firstOrNull { it.wire == text }
    }
}

/**
 * Человек семьи. [hasApp] = false — профиль без телефона (01-family п. 1.2): у него нет своих телефонов,
 * его список желаний ведут взрослые. [left] — человек вышел из семьи или его удалили: его желания остаются
 * у семьи с пометкой «вышел» (п. 1.6), но сам он семью больше не видит.
 */
data class Person(val id: String, val role: Role, val hasApp: Boolean = true, val left: Boolean = false)
