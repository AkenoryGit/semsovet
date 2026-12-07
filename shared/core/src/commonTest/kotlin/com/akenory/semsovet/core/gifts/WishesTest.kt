package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.wire.FileRef
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WishesTest {
    private val s = Money.SPACE

    @Test
    fun money() {
        assertEquals("12${s}000${s}₽", Money.rub(12_000))
        assertEquals("950${s}₽", Money.rub(950))
        assertEquals("1${s}234${s}567", Money.group(1_234_567))
    }

    @Test
    fun pricesTypedByPeople() {
        assertEquals(PriceInput.Ok(null), Wishes.price("  "))
        assertEquals(PriceInput.Ok(Price(6000)), Wishes.price("6000"))
        assertEquals(PriceInput.Ok(Price(6000)), Wishes.price("6 000 ₽"))
        assertEquals(PriceInput.Ok(Price(1500)), Wishes.price("1,5 тыс"))
        assertEquals(PriceInput.Ok(Price(10_000, 15_000)), Wishes.price("10–15 тыс."))
        assertEquals(PriceInput.Ok(Price(10_000, 15_000)), Wishes.price("10 000 - 15 000"))
        assertEquals(PriceInput.Ok(Price(15_000)), Wishes.price("15к"))
        assertTrue(Wishes.price("дорого") is PriceInput.Wrong)
        assertTrue(Wishes.price("15–10 тыс.") is PriceInput.Wrong)

        assertEquals("≈ 6${s}000${s}₽", Wishes.priceText(Price(6000)))
        assertEquals("10–15 тыс.${s}₽", Wishes.priceText(Price(10_000, 15_000)))
        assertEquals("1${s}500–2${s}500${s}₽", Wishes.priceText(Price(1500, 2500)))
        assertEquals("6 000", Wishes.priceInput(Price(6000)))
        assertEquals("10–15 тыс.", Wishes.priceInput(Price(10_000, 15_000)))
        assertEquals(Price(10_000, 15_000), Price.decode(Price(10_000, 15_000).encode()))
        assertNull(Price.decode("abc"))
    }

    @Test
    fun fieldsAndChanges() {
        val wish = Wish("w1", "Кофемолка жерновая", "V", Price(6000), listOf("ozon.ru/product/1"), "Дом", "Серая")
        assertEquals(wish, Wishes.parse("w1", Wishes.fields(wish)))
        assertEquals("≈ 6${s}000${s}₽ · Дом", Wishes.subtitle(wish))
        assertNull(Wishes.subtitle(Wish("w2", "Билеты", "W")))

        val after = wish.copy(price = Price(5500), note = null)
        assertEquals(mapOf(Wishes.PRICE to "5500", Wishes.NOTE to null), Wishes.changes(wish, after))
        assertEquals(Wishes.fields(wish), Wishes.changes(null, wish))
    }

    @Test
    fun linksForBrowserAndNewWish() {
        assertEquals("https://ozon.ru/product/1", Wishes.url("ozon.ru/product/1"))
        assertEquals("http://shop.test/a", Wishes.url("http://shop.test/a"))
        assertEquals("HTTPS://Shop.test", Wishes.url("HTTPS://Shop.test"))
        assertTrue(Wishes.isNew(Wish("w1", "", "V")))
        assertFalse(Wishes.isNew(Wish("w1", "Самокат", "V")))
    }

    @Test
    fun photos() {
        val full = FileRef("a".repeat(32), 300_000, "1".repeat(64))
        val thumb = FileRef("b".repeat(32), 20_000, "2".repeat(64))
        val wish = Wish("w1", "", "V", photos = listOf(WishPhoto(full, thumb)))
        assertEquals(wish, Wishes.parse("w1", Wishes.fields(wish)))
        assertEquals("Без названия", Wishes.shownTitle(wish))
        assertTrue(Wishes.canSave(null, photos = 1, child = true))
        assertEquals(false, Wishes.canSave(null, photos = 1, child = false))
        assertEquals(false, Wishes.canSave(null, photos = 0, child = true))
        assertNull(WishPhoto.decode("испорчено"))
    }

    @Test
    fun orderByImportance() {
        var list = emptyList<Wish>()
        listOf("Кофемолка", "Настолка", "Термокружка", "Билеты").forEach { title ->
            list = Wishes.sorted(list + Wish(title, title, Wishes.newPosition(list)))
        }
        assertEquals(listOf("Кофемолка", "Настолка", "Термокружка", "Билеты"), list.map { it.title })

        // Билеты перетащили наверх: меняется позиция только у них.
        val top = list[3].copy(position = Wishes.moved(list, 3, 0))
        list = Wishes.sorted(list.dropLast(1) + top)
        assertEquals(listOf("Билеты", "Кофемолка", "Настолка", "Термокружка"), list.map { it.title })

        // Кофемолку — вниз, в самый конец.
        val down = list[1].copy(position = Wishes.moved(list, 1, 3))
        list = Wishes.sorted(list.filter { it.id != down.id } + down)
        assertEquals(listOf("Билеты", "Настолка", "Термокружка", "Кофемолка"), list.map { it.title })
    }

    @Test
    fun textsFromFields() {
        assertEquals("Наушники с шумодавом", Wishes.title("  Наушники   с шумодавом "))
        assertNull(Wishes.title(""))
        assertNull(Wishes.title("я".repeat(81)))
        assertEquals(listOf("ozon.ru/t/abc", "https://www.wildberries.ru/catalog/1"), Wishes.links(" ozon.ru/t/abc\nhttps://www.wildberries.ru/catalog/1 ozon.ru/t/abc серый"))
        assertNull(Wishes.note("  "))
        assertEquals("4 желания", Wishes.count(4))
        assertEquals("1 желание", Wishes.count(1))
    }
}
