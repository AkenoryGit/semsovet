package com.akenory.semsovet.core.notify

import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.menu.Dish
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopListMeta
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopSummary
import com.akenory.semsovet.core.shop.ShopTrips
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoticesTest {
    private val names = mapOf("pasha" to "Паша", "anya" to "Аня", "tema" to "Тёма", "nina" to "Нина")
    private val products = ShopListMeta(ShopLists.PRODUCTS, "Продукты")
    private val t0 = 1_800_000_000_000L

    private fun item(id: String, by: String?, need: Boolean = true) = ShopItem(id, id, addedBy = by, need = need)

    private fun shop(vararg items: ShopItem, meta: ShopListMeta = products) = listOf(ShopListNow(meta, items.toList()))

    private fun wish(id: String, title: String = id) = Wish(id, title, "a")

    /** Паша смотрит на свой телефон: первый обмен запоминает, второй — показывает новое. */
    private fun twice(before: NoticeInput, after: NoticeInput, at: Long = t0 + 1000): NoticeResult {
        val first = Notices.next(null, before, t0)
        assertTrue(first.notices.isEmpty(), "первый обмен после входа ничего не показывает")
        return Notices.next(first.state, after, at)
    }

    @Test
    fun shopSummaryGroupsByPersonAndWaitsHalfHour() {
        val before = NoticeInput("pasha", names, shop(item("milk", "anya")))
        val after = before.copy(lists = shop(item("milk", "anya"), item("bread", "anya"), item("eggs", "anya"), item("tea", "pasha")))
        val result = twice(before, after)
        assertEquals(listOf("Аня · добавлено в «Продукты»: 2 товара"), result.notices.map { it.text })
        assertEquals(NoticeKind.SHOP, result.notices.single().kind)

        // Через 10 минут Аня добавила ещё — ждёт; через 30 минут после первой сводки — приходит одной сводкой.
        val more = after.copy(lists = shop(item("milk", "anya"), item("bread", "anya"), item("eggs", "anya"), item("tea", "pasha"), item("salt", "anya"), item("rice", "tema")))
        val early = Notices.next(result.state, more, t0 + 10 * 60_000)
        assertTrue(early.notices.isEmpty())
        val due = Notices.next(early.state, more, t0 + 1000 + ShopSummary.EVERY_MS)
        assertEquals(setOf("Аня · добавлено в «Продукты»: 1 товар", "Тёма · добавлено в «Продукты»: 1 товар"), due.notices.map { it.text }.toSet())
        assertTrue(Notices.next(due.state, more, t0 + 3 * ShopSummary.EVERY_MS).notices.isEmpty(), "показанное второй раз не приходит")
    }

    @Test
    fun boughtAndAddedAgainIsNewAgain() {
        val before = NoticeInput("pasha", names, shop(item("milk", "anya")))
        val bought = Notices.next(Notices.next(null, before, t0).state, before.copy(lists = shop(item("milk", "anya", need = false))), t0 + 1000)
        assertTrue(bought.notices.isEmpty())
        val again = Notices.next(bought.state, before, t0 + 2000)
        assertEquals(listOf("Аня · добавлено в «Продукты»: 1 товар"), again.notices.map { it.text })
    }

    @Test
    fun goingToShopOncePerPress() {
        val now = t0 + 1000
        val before = NoticeInput("pasha", names, shop())
        val after = before.copy(lists = shop(meta = products.copy(going = mapOf("anya" to now - 60_000, "pasha" to now - 1000))))
        val result = twice(before, after, now)
        assertEquals(listOf("Аня идёт в магазин — добавьте, что нужно"), result.notices.map { it.text })
        assertTrue(Notices.next(result.state, after, now + 5000).notices.isEmpty(), "то же нажатие второй раз не приходит")
        // Нажатие больше часа назад — уже не новость.
        val stale = before.copy(lists = shop(meta = products.copy(going = mapOf("tema" to now - ShopTrips.HOUR_MS - 1))))
        assertTrue(twice(before, stale, now).notices.isEmpty())
    }

    @Test
    fun newWishesOnceADay() {
        val before = NoticeInput("pasha", names, wishes = mapOf("anya" to listOf(wish("w1"))))
        val after = before.copy(wishes = mapOf("anya" to listOf(wish("w1"), wish("w2"), wish("w3")), "pasha" to listOf(wish("mine"))))
        val result = twice(before, after)
        assertEquals(listOf("Аня · 2 новых желания"), result.notices.map { it.text })
        assertEquals(NoticeKind.GIFTS, result.notices.single().kind)

        val more = after.copy(wishes = after.wishes + ("anya" to listOf(wish("w1"), wish("w2"), wish("w3"), wish("w4"))))
        assertTrue(Notices.next(result.state, more, t0 + 60 * 60_000).notices.isEmpty(), "раз в день")
        val tomorrow = Notices.next(result.state, more, t0 + 1000 + Notices.DAY_MS)
        assertEquals(listOf("Аня · 1 новое желание"), tomorrow.notices.map { it.text })
    }

    @Test
    fun takenIsSecretAndNamesWish() {
        val before = NoticeInput("pasha", names, wishes = mapOf("anya" to listOf(wish("w1", "Наушники"))))
        val after = before.copy(secrets = mapOf("anya" to mapOf("w1" to WishSecret(takerId = "nina"))))
        val notice = twice(before, after).notices.single()
        assertEquals("Подарки · Аня", notice.title)
        assertEquals("Нина дарит «Наушники»", notice.text)
        assertTrue(notice.secret)
        // Сам взял — не уведомляем.
        val mine = before.copy(secrets = mapOf("anya" to mapOf("w1" to WishSecret(takerId = "pasha"))))
        assertTrue(twice(before, mine).notices.isEmpty())
    }

    @Test
    fun giftSecretOfMeIsNeverShown() {
        // Тайна подарков: даже если тайное «для Паши» оказалось бы на его телефоне, уведомления о нём нет.
        val before = NoticeInput("pasha", names, wishes = mapOf("pasha" to listOf(wish("w1", "Удочка"))))
        val after = before.copy(
            secrets = mapOf("pasha" to mapOf("w1" to WishSecret(takerId = "anya"))),
            ideas = mapOf("pasha" to listOf(wish("idea", "Палатка").copy(ideaBy = "anya"))),
        )
        assertTrue(twice(before, after).notices.isEmpty())
    }

    @Test
    fun switchedOffRemembersButStaysQuiet() {
        val before = NoticeInput("pasha", names, shop(item("milk", "anya")), wishes = mapOf("anya" to listOf(wish("w1"))))
        val after = before.copy(
            lists = shop(item("milk", "anya"), item("bread", "anya")),
            wishes = mapOf("anya" to listOf(wish("w1"), wish("w2"))),
            shopOn = false,
            giftsOn = false,
        )
        val off = twice(before, after)
        assertTrue(off.notices.isEmpty())
        // Включили — старое не приходит.
        assertTrue(Notices.next(off.state, after.copy(shopOn = true, giftsOn = true), t0 + Notices.DAY_MS * 2).notices.isEmpty())
    }

    @Test
    fun myWantPlannedBySomeoneElse() {
        val today = LocalDate(2026, 12, 14)
        val want = Want("w1", "Печёночный торт", "pasha", 1)
        val alien = Want("w2", "Борщ", "anya", 1)
        val before = NoticeInput("pasha", names, wants = listOf(want, alien), today = today)
        fun day(wantId: String, by: String) = MenuDay(LocalDate(2026, 12, 17), mapOf(Meal.DINNER to Dish("x", wantId = wantId, by = by)))
        val after = before.copy(menuDays = listOf(day("w1", "anya")))
        val result = twice(before, after)
        assertEquals(listOf("Твою хотелку «Печёночный торт» поставили на четверг"), result.notices.map { it.text })
        assertEquals(NoticeKind.MENU, result.notices.single().kind)
        // Повторно — тихо; сам поставил или чужая хотелка — тоже тихо; выключено — тихо.
        assertTrue(Notices.next(result.state, after, t0 + 2000).notices.isEmpty())
        assertTrue(twice(before, before.copy(menuDays = listOf(day("w1", "pasha")))).notices.isEmpty())
        assertTrue(twice(before, before.copy(menuDays = listOf(day("w2", "tema")))).notices.isEmpty())
        assertTrue(twice(before, after.copy(menuOn = false)).notices.isEmpty())
    }

    @Test
    fun stateSurvivesStorage() {
        val state = NoticeState(shopSeen = setOf("products/milk"), shopAt = t0, going = mapOf("products/anya" to t0), wishesSeen = setOf("anya/w1"))
        assertEquals(state, Notices.decode(Notices.encode(state)))
        assertNull(Notices.decode("испорчено"))
        assertNull(Notices.decode(null))
    }
}
