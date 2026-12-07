package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.sync.Entities
import com.akenory.semsovet.core.sync.ScopeKind
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Тайное по желанию (шаг 2.4, 02-gifts п. 2.3): правки складываются в записи и обратно. */
class SecretsTest {
    private val s = Money.SPACE
    private val records = mutableListOf<SecretRecord>()
    private var ids = 0

    private fun newId() = "r${++ids}"

    /** Как телефон: правка ложится на запись с тем же номером, поля дописываются. */
    private fun apply(edits: List<SecretEdit>) = edits.forEach { edit ->
        val i = records.indexOfFirst { it.entity == edit.entity && it.id == edit.id }
        if (i < 0) records += SecretRecord(edit.entity, edit.id, edit.fields) else records[i] = records[i].copy(fields = records[i].fields + edit.fields)
    }

    private fun secret(wish: String = "w1") = GiftSecrets.parse(records)[wish]

    @Test
    fun allLiveInSecretScope() {
        GiftSecrets.ENTITIES.forEach { assertEquals(ScopeKind.GIFT, Entities.scopeKindOf(it), it) }
    }

    @Test
    fun votesForSeveralWishesAndBack() {
        apply(GiftSecrets.vote(records, "w1", "pasha", true, ::newId))
        apply(GiftSecrets.vote(records, "w2", "pasha", true, ::newId))
        apply(GiftSecrets.vote(records, "w1", "nina", true, ::newId))
        assertEquals(listOf("pasha", "nina"), secret()!!.voters)
        assertEquals("2 голоса", GiftSecrets.votesText(secret()!!.voters.size))
        // Снял голос — запись та же, не новая.
        apply(GiftSecrets.vote(records, "w1", "pasha", false, ::newId))
        assertEquals(listOf("nina"), secret()!!.voters)
        assertEquals(3, records.size)
        assertTrue(GiftSecrets.hasVoted(GiftSecrets.parse(records), "pasha"))
        assertFalse(GiftSecrets.hasVoted(GiftSecrets.parse(records), "tema"))
    }

    @Test
    fun bookingAndBought() {
        apply(listOf(GiftSecrets.take("w1", "pasha")))
        assertEquals("Берёт Паша", GiftSecrets.status(secret(), Price(5000), "nina") { "Паша" })
        assertEquals("Вы берёте на себя", GiftSecrets.status(secret(), null, "pasha") { "Паша" })
        assertTrue(GiftSecrets.canMarkBought(secret()!!, "pasha"))
        assertFalse(GiftSecrets.canMarkBought(secret()!!, "nina"))
        apply(listOf(GiftSecrets.bought("w1", "pasha", true)))
        assertEquals("Куплено", GiftSecrets.status(secret(), null, "nina") { "Паша" })
        apply(listOf(GiftSecrets.bought("w1", "pasha", false), GiftSecrets.release("w1")))
        assertNull(GiftSecrets.status(secret(), null, "nina") { "Паша" })
    }

    @Test
    fun chipInTogether() {
        apply(GiftSecrets.startGroup(records, "w1", "anya", ::newId))
        assertEquals("Скидываются: 1 человек", GiftSecrets.poolText(secret()!!, Price(5000)))
        apply(GiftSecrets.share(records, "w1", "anya", 2000, ::newId))
        apply(GiftSecrets.share(records, "w1", "nina", 1000, ::newId))
        assertEquals("Скидываются: 3${s}000 из 5${s}000${s}₽", GiftSecrets.status(secret(), Price(5000), "pasha") { it })
        assertEquals("Скидываются: собрано 3${s}000${s}₽", GiftSecrets.poolText(secret()!!, null))
        assertEquals("Скидываются: 3${s}000 из 15${s}000${s}₽", GiftSecrets.poolText(secret()!!, Price(10_000, 15_000)))
        assertTrue(GiftSecrets.canMarkBought(secret()!!, "nina"))
        apply(GiftSecrets.leave(records, "w1", "nina"))
        assertEquals(listOf(Share("anya", 2000)), secret()!!.shares)
        assertFalse(GiftSecrets.canMarkBought(secret()!!, "nina"))
        // Отменили общий подарок — долей не видно.
        apply(listOf(GiftSecrets.release("w1")))
        assertTrue(secret()!!.shares.isEmpty())
        assertFalse(secret()!!.group)
    }

    @Test
    fun comments() {
        assertNull(GiftSecrets.comment("w1", "pasha", "   ", 1, "c0"))
        assertNull(GiftSecrets.comment("w1", "pasha", "x".repeat(201), 1, "c0"))
        apply(listOfNotNull(GiftSecrets.comment("w1", "nina", "уже есть похожие", 20, "c2")))
        apply(listOfNotNull(GiftSecrets.comment("w1", "pasha", "  на  Озоне дешевле ", 10, "c1")))
        assertEquals(listOf("на Озоне дешевле", "уже есть похожие"), secret()!!.comments.map { it.text })
        assertEquals(listOf("pasha", "nina"), secret()!!.comments.map { it.by })
    }

    @Test
    fun budgetAndGifted() {
        apply(listOf(GiftSecrets.budget("birthday-anya", 15_000)))
        assertEquals(mapOf("birthday-anya" to 15_000L), GiftSecrets.budgets(records))
        assertEquals("бюджет до 15${s}000${s}₽", GiftSecrets.budgetText(15_000))
        apply(listOf(GiftSecrets.budget("birthday-anya", null)))
        assertTrue(GiftSecrets.budgets(records).isEmpty())

        apply(listOf(GiftSecrets.take("w1", "pasha"), GiftSecrets.bought("w1", "pasha", true, now = 42)))
        assertEquals(42L, secret()!!.boughtAt)
        val bought = LocalDate(2026, 12, 10)
        assertTrue(GiftSecrets.gifted(secret(), bought, LocalDate(2026, 12, 19)))
        assertFalse(GiftSecrets.gifted(secret(), bought, LocalDate(2026, 12, 1)), "куплено после повода — ждёт следующего")
        assertFalse(GiftSecrets.gifted(secret(), bought, null))
        assertEquals("Подарено", GiftSecrets.status(secret(), null, "nina", gifted = true) { "Паша" })
    }
}
