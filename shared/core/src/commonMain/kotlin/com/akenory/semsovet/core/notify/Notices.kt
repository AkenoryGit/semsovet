package com.akenory.semsovet.core.notify

import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.menu.MenuDay
import com.akenory.semsovet.core.menu.MenuDays
import com.akenory.semsovet.core.menu.Want
import com.akenory.semsovet.core.shop.ShopItem
import com.akenory.semsovet.core.shop.ShopListMeta
import com.akenory.semsovet.core.shop.ShopSummary
import com.akenory.semsovet.core.shop.ShopTrips
import kotlinx.serialization.Serializable
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json

/** Раздел уведомления (06-home п. 6.4): каждый выключается в «Ещё». */
enum class NoticeKind { SHOP, GIFTS, MENU }

/**
 * Уведомление о новом (шаг 1.9г). [key] — одно на тему: новое с тем же ключом заменяет прежнее. [secret] — о тайном
 * (кто что дарит): на заблокированном экране Android — только «Подарки: есть новое».
 */
data class Notice(val kind: NoticeKind, val key: String, val title: String, val text: String, val secret: Boolean = false)

/** Список покупок на телефоне: описание и товары. */
data class ShopListNow(val meta: ShopListMeta, val items: List<ShopItem>)

/**
 * Что сейчас на телефоне — из этого складываются уведомления. [wishes], [ideas] и [secrets] — по остальным людям семьи
 * (получатель → его желания, тайные идеи для него, тайное по желаниям); своего тайного телефон и не получает.
 */
data class NoticeInput(
    val me: String,
    val names: Map<String, String>,
    val lists: List<ShopListNow> = emptyList(),
    val wishes: Map<String, List<Wish>> = emptyMap(),
    val ideas: Map<String, List<Wish>> = emptyMap(),
    val secrets: Map<String, Map<String, WishSecret>> = emptyMap(),
    val shopOn: Boolean = true,
    val giftsOn: Boolean = true,
    /** Меню (шаг 4.1): хотелки и дни меню; [today] — сегодня в поясе телефона. */
    val wants: List<Want> = emptyList(),
    val menuDays: List<MenuDay> = emptyList(),
    val today: LocalDate? = null,
    val menuOn: Boolean = true,
)

/**
 * Что телефон уже видел — хранится в его базе между обменами. Ключи товаров — «список/товар», желаний —
 * «человек/желание», броней — «получатель/желание/кто», походов в магазин — «список/человек» → время нажатия.
 */
@Serializable
data class NoticeState(
    val shopSeen: Set<String> = emptySet(),
    val shopAt: Long? = null,
    val going: Map<String, Long> = emptyMap(),
    val wishesSeen: Set<String> = emptySet(),
    val wishesAt: Long? = null,
    val takenSeen: Set<String> = emptySet(),
    val plannedSeen: Set<String> = emptySet(),
)

/** Уведомления этого обмена и что запомнить к следующему. */
data class NoticeResult(val notices: List<Notice>, val state: NoticeState)

/**
 * Уведомления о новом (02-gifts п. 2.7, 03-shopping п. 3.3 и 3.5, 06-home п. 6.4, шаг 1.9г). Пуш несёт только «есть
 * новое»: телефон обменивается и сам сравнивает, что появилось с прошлого обмена, — поэтому в уведомлениях нет ничего,
 * чего телефону не положено видеть (тайное получателя до него не доходит вовсе).
 *
 * - «Покупки»: «Аня · добавлено в «Продукты»: 3 товара» — сводкой не чаще раза в 30 минут ([ShopSummary]); добавленное
 *   за паузу копится до следующей сводки. «Паша идёт в магазин — добавьте, что нужно» — сразу, по разу на нажатие.
 * - «Подарки»: «Аня · 2 новых желания» — не чаще раза в день; «Паша дарит «Наушники»» — сразу, тайное.
 * - Своё не показываем; первый обмен после входа только запоминает, что есть, — иначе пришло бы всё сразу. Выключенный
 *   раздел тоже запоминает: включили — приходит только новое.
 */
object Notices {
    const val DAY_MS = 24 * 60 * 60 * 1000L

    const val SHOP_TITLE = "Покупки"
    const val GIFTS_TITLE = "Подарки"
    const val MENU_TITLE = "Меню"

    /** «Твою хотелку «Печёночный торт» поставили на четверг» (04-menu п. 4.1). */
    fun planned(want: String, day: String): String = "Твою хотелку «$want» поставили $day"

    /** Текст тайного на заблокированном экране. */
    const val SECRET_PUBLIC = "Подарки: есть новое"

    fun newWishes(person: String, count: Int): String = "$person · ${Plural.count(count, "новое желание", "новых желания", "новых желаний")}"

    /** Без «взял/взяла»: пол человека приложение не знает. */
    fun taken(taker: String, wish: String): String = "$taker дарит «$wish»"

    fun takenTitle(recipient: String): String = "$GIFTS_TITLE · $recipient"

    fun next(state: NoticeState?, input: NoticeInput, now: Long): NoticeResult {
        val notices = mutableListOf<Notice>()
        val first = state == null
        val old = state ?: NoticeState()
        val name = { id: String -> input.names[id]?.trim()?.takeIf { it.isNotEmpty() } }

        // Покупки: что добавили другие.
        val need = input.lists.flatMap { list -> list.items.filter { it.need }.map { "${list.meta.id}/${it.id}" to (list to it) } }.toMap()
        val shopNew = need.filterKeys { it !in old.shopSeen }.values.filter { (_, item) -> item.addedBy != null && item.addedBy != input.me }
        val shopDue = ShopSummary.due(old.shopAt, now)
        val shopSay = !first && input.shopOn && shopNew.isNotEmpty() && shopDue
        if (shopSay) {
            shopNew.groupBy { (list, item) -> list.meta.id to item.addedBy!! }.forEach { (key, added) ->
                val (listId, who) = key
                val person = name(who) ?: return@forEach
                notices += Notice(NoticeKind.SHOP, "shop/$listId/$who", SHOP_TITLE, ShopSummary.added(person, added.size, added.first().first.meta.name))
            }
        }
        // Ждут следующей сводки — добавленное другими во время паузы; остальное нужное — уже видели.
        val held = if (!first && input.shopOn && !shopDue) shopNew.map { (list, item) -> "${list.meta.id}/${item.id}" }.toSet() else emptySet()
        val shopSeen = need.keys - held

        // Покупки: кто идёт в магазин.
        val going = input.lists.flatMap { list -> list.meta.going.map { (who, at) -> "${list.meta.id}/$who" to at } }.toMap()
        if (!first && input.shopOn) {
            input.lists.flatMap { list -> list.meta.going.map { (who, at) -> who to at } }
                .filter { (who, at) -> who != input.me && now - at in 0 until ShopTrips.HOUR_MS }
                .filter { (who, at) -> input.lists.none { list -> (old.going["${list.meta.id}/$who"] ?: 0L) >= at } }
                .distinctBy { it.first }
                .forEach { (who, _) ->
                    val person = name(who) ?: return@forEach
                    notices += Notice(NoticeKind.SHOP, "going/$who", SHOP_TITLE, ShopSummary.going(person))
                }
        }

        // Подарки: новые желания остальных.
        val others = input.wishes.filterKeys { it != input.me }
        val wishes = others.flatMap { (who, list) -> list.filter { it.done == null && it.ideaBy == null }.map { "$who/${it.id}" to who } }.toMap()
        val wishNew = wishes.filterKeys { it !in old.wishesSeen }
        val wishDue = old.wishesAt == null || now - old.wishesAt >= DAY_MS
        val wishSay = !first && input.giftsOn && wishNew.isNotEmpty() && wishDue
        if (wishSay) {
            wishNew.values.groupingBy { it }.eachCount().forEach { (who, count) ->
                val person = name(who) ?: return@forEach
                notices += Notice(NoticeKind.GIFTS, "wishes/$who", GIFTS_TITLE, newWishes(person, count))
            }
        }
        val wishHeld = if (!first && input.giftsOn && !wishDue) wishNew.keys else emptySet()
        val wishesSeen = wishes.keys - wishHeld

        // Подарки: кто что дарит. Своё тайное (input.me как получатель) не разбираем, даже если оно как-то попало.
        val bookings = input.secrets.filterKeys { it != input.me }.flatMap { (recipient, secrets) ->
            secrets.mapNotNull { (wishId, secret) ->
                val taker = secret.takerId?.takeIf { it != input.me } ?: return@mapNotNull null
                Triple(recipient, wishId, taker)
            }
        }
        if (!first && input.giftsOn) {
            bookings.filter { (recipient, wishId, taker) -> "$recipient/$wishId/$taker" !in old.takenSeen }.forEach { (recipient, wishId, taker) ->
                val title = (input.wishes[recipient].orEmpty() + input.ideas[recipient].orEmpty()).firstOrNull { it.id == wishId }?.title ?: return@forEach
                val who = name(recipient) ?: return@forEach
                val by = name(taker) ?: return@forEach
                notices += Notice(NoticeKind.GIFTS, "taken/$recipient/$wishId", takenTitle(who), taken(by, title), secret = true)
            }
        }

        // Меню: мою хотелку поставили в меню (кто-то другой).
        val planned = input.today?.let { today ->
            val mine = input.wants.filter { it.author == input.me && it.cookedAt == null }.associateBy { it.id }
            input.menuDays.filter { it.date >= today }.flatMap { day ->
                day.dishes.values.mapNotNull { dish ->
                    val want = dish.wantId?.let(mine::get) ?: return@mapNotNull null
                    if (dish.by == null || dish.by == input.me) return@mapNotNull null
                    Triple("${want.id}/${day.date}", want, day.date)
                }
            }.distinctBy { it.first }
        }.orEmpty()
        if (!first && input.menuOn && input.today != null) {
            planned.filter { it.first !in old.plannedSeen }.forEach { (key, want, date) ->
                notices += Notice(NoticeKind.MENU, "want/$key", MENU_TITLE, planned(want.name, MenuDays.onDay(date, input.today)))
            }
        }

        val next = NoticeState(
            shopSeen = shopSeen,
            shopAt = if (shopSay) now else old.shopAt,
            going = going,
            wishesSeen = wishesSeen,
            wishesAt = if (wishSay) now else old.wishesAt,
            takenSeen = bookings.map { (recipient, wishId, taker) -> "$recipient/$wishId/$taker" }.toSet(),
            plannedSeen = planned.map { it.first }.toSet(),
        )
        return NoticeResult(notices, next)
    }

    private val json = Json { ignoreUnknownKeys = true }

    fun encode(state: NoticeState): String = json.encodeToString(NoticeState.serializer(), state)

    /** Испорченное или от старой версии — как будто не было: следующий обмен только запомнит. */
    fun decode(text: String?): NoticeState? = text?.let { runCatching { json.decodeFromString(NoticeState.serializer(), it) }.getOrNull() }
}
