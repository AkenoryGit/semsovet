package com.akenory.semsovet.core.home

import com.akenory.semsovet.core.family.DateKind
import com.akenory.semsovet.core.family.ImportantDates
import com.akenory.semsovet.core.family.Upcoming
import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.menu.Meal
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.menu.Wants
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.family.ImportantDate
import kotlinx.datetime.LocalDate

/** Карточка Главной «Сегодня» (06-home п. 6.1). Показывается, только если есть что показать. */
sealed interface TodayCard {
    /** «Продукты — 7» и первые товары. */
    data class Shop(val count: Int, val first: List<String>) : TodayCard

    /** «ДР Ани · сб 19.12 · через 6 дней» и лидер голосования. [personId] — кому дарим (у праздника — null). */
    data class Occasion(val title: String, val whenText: String, val personId: String?, val leader: String?, val votes: Int) : TodayCard

    /** «Ужин · Печёночный торт» и чья хотелка. */
    data class Menu(val meal: Meal, val dish: String, val wantOf: String?) : TodayCard

    /** Новые хотелки семьи за сутки: «Тёма хочет блинчики». */
    data class Fresh(val lines: List<String>) : TodayCard
}

/** Что известно телефону для Главной. Разделы, которых у человека нет (родственнику — меню и покупки), — пустые. */
data class TodayInput(
    val me: String,
    /** id → имя, без вышедших. */
    val people: Map<String, String>,
    val dates: List<ImportantDate>,
    val today: LocalDate,
    val now: Long,
    val products: List<ShopItem> = emptyList(),
    val wants: List<Want> = emptyList(),
    val menuDays: List<MenuDay> = emptyList(),
    val wishes: Map<String, List<Wish>> = emptyMap(),
    val secrets: Map<String, Map<String, WishSecret>> = emptyMap(),
)

/** Правила Главной: карточки по порядку макета (покупки, повод, меню, новое), без пустых. */
object Today {
    /** Повод показываем за месяц — раньше он только отвлекает. */
    const val OCCASION_DAYS = 30
    const val SHOP_FIRST = 4
    const val FRESH_MAX = 3
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun cards(input: TodayInput): List<TodayCard> = listOfNotNull(
        shop(input),
        occasion(input),
        menu(input),
        fresh(input),
    )

    /** «Доброе утро, Паша» — по часу на телефоне, как в макете Главной. */
    fun greeting(hour: Int, name: String?): String {
        val hello = when (hour) {
            in 5..11 -> "Доброе утро"
            in 12..16 -> "Добрый день"
            in 17..22 -> "Добрый вечер"
            else -> "Доброй ночи"
        }
        return if (name.isNullOrBlank()) hello else "$hello, $name"
    }

    fun shop(input: TodayInput): TodayCard.Shop? {
        val need = input.products.filter { it.need }
        if (need.isEmpty()) return null
        return TodayCard.Shop(need.size, need.take(SHOP_FIRST).map { it.name })
    }

    /**
     * Ближайший повод в пределах месяца, кроме своего дня рождения и своих дат «для меня»: о своём подарке
     * человек не должен знать (02-gifts). Лидер — желание с наибольшим числом голосов, у праздника его нет.
     */
    fun occasion(input: TodayInput): TodayCard.Occasion? {
        val next = ImportantDates.upcoming(input.dates.filter { it.personId != input.me && (it.personId == null || it.personId in input.people) }, input.today)
            .firstOrNull { it.inDays <= OCCASION_DAYS } ?: return null
        val personId = next.date.personId
        val (leader, votes) = personId?.let { leader(input.wishes[it].orEmpty(), input.secrets[it].orEmpty()) } ?: (null to 0)
        return TodayCard.Occasion(title(next, input.people), ImportantDates.whenText(next), personId, leader, votes)
    }

    private fun title(next: Upcoming, people: Map<String, String>): String {
        val name = next.date.personId?.let { people[it] }
        return when {
            next.date.kind == DateKind.BIRTHDAY && name != null -> "ДР · $name"
            else -> next.date.title
        }
    }

    /** Лидер голосования среди неисполненных желаний: больше голосов, при равенстве — выше в списке. */
    fun leader(wishes: List<Wish>, secrets: Map<String, WishSecret>): Pair<String?, Int> {
        val best = Wishes.sorted(Wishes.active(wishes)).map { it to (secrets[it.id]?.voters?.size ?: 0) }
            .filter { it.second > 0 }.maxByOrNull { it.second } ?: return null to 0
        return Wishes.shownTitle(best.first) to best.second
    }

    /** «2 голоса» — подпись к лидеру. */
    fun votesText(n: Int): String = GiftSecrets.votesText(n)

    /** Меню на сегодня: ужин, а если его нет — первое, что стоит на сегодня. */
    fun menu(input: TodayInput): TodayCard.Menu? {
        val day = input.menuDays.firstOrNull { it.date == input.today } ?: return null
        val (meal, dish) = day.dishes[Meal.DINNER]?.let { Meal.DINNER to it }
            ?: Meal.entries.firstNotNullOfOrNull { m -> day.dishes[m]?.let { m to it } } ?: return null
        val want = dish.wantId?.let { id -> input.wants.firstOrNull { it.id == id } }
        return TodayCard.Menu(meal, dish.text, want?.let { input.people[it.author] })
    }

    /** Новые хотелки за сутки от других: «Тёма хочет блинчики». Своё не показываем. */
    fun fresh(input: TodayInput): TodayCard.Fresh? {
        val news = Wants.active(input.wants, com.akenory.semsovet.core.menu.WantSort.FRESH)
            .filter { it.author != input.me && input.now - it.createdAt in 0 until DAY_MS }
        if (news.isEmpty()) return null
        val lines = news.take(FRESH_MAX).map { "${input.people[it.author] ?: "Кто-то"} хочет ${it.name.replaceFirstChar { c -> c.lowercaseChar() }}" }
        val more = news.size - FRESH_MAX
        return TodayCard.Fresh(if (more > 0) lines + "и ещё ${Plural.count(more, "хотелка", "хотелки", "хотелок")}" else lines)
    }
}
