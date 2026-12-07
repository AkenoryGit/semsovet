package com.akenory.semsovet.core.gifts

import kotlin.test.Test
import kotlin.test.assertEquals

class IdeasTest {
    private val names = mapOf("pasha" to "Паша", "anya" to "Аня")

    @Test
    fun markAndButton() {
        val idea = Wish("i1", "Чехол", "a", note = "Старый треснул", ideaBy = "pasha")
        assertEquals("ваша идея", GiftIdeas.mark(idea, "pasha", names::getValue))
        assertEquals("идея Паши", GiftIdeas.mark(idea, "nina", names::getValue))
        assertEquals("идея семьи", GiftIdeas.mark(idea.copy(ideaBy = null), "nina", names::getValue))
        assertEquals("Идея для Ани", GiftIdeas.forWhom("Аня"))
        assertEquals("Идея для бабушки Нины", GiftIdeas.forWhom("бабушка Нина"))
    }

    @Test
    fun ideaIsStoredLikeWishWithAuthor() {
        val idea = Wish("i1", "Чехол", "a", price = Price(1500), ideaBy = "pasha")
        assertEquals(idea, Wishes.parse("i1", Wishes.fields(idea)))
        assertEquals("pasha", Wishes.fields(idea)[Wishes.IDEA_BY])
        assertEquals(null, Wishes.fields(Wish("w1", "Плед", "a"))[Wishes.IDEA_BY])
    }
}
