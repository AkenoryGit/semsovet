package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.format.Names

/**
 * Тайные идеи (02-gifts п. 2.5, шаг 2.7): подарок, которого нет в списке человека, — запись `gift_idea` в его
 * тайной области `gift:<человек>`. Поля — как у желания ([Wishes.fields]) и автор [Wish.ideaBy]; голоса, бронь и
 * «куплено» — те же тайные записи по номеру идеи. Получатель идей не видит: сервер их ему не присылает.
 */
object GiftIdeas {
    const val ENTITY = "gift_idea"

    /** Пометка в чужом списке: «ваша идея», «идея Паши». */
    fun mark(idea: Wish, me: String, name: (String) -> String): String = when (val by = idea.ideaBy) {
        null -> "идея семьи"
        me -> "ваша идея"
        else -> "идея ${Names.genitive(name(by))}"
    }

    /** Главная кнопка в чужом списке: «Идея для Ани». */
    fun forWhom(name: String): String = "Идея для ${Names.genitive(name)}"

    /** Новые — в конце, как добавляли. */
    fun sorted(ideas: List<Wish>): List<Wish> = Wishes.sorted(ideas)
}
