package com.akenory.semsovet.core.gifts

import kotlinx.datetime.LocalDate

import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.order.Positions
import com.akenory.semsovet.core.wire.FileRef

/** Цена желания в рублях: примерно ([min] == [max]) или вилкой «10–15 тыс.». */
data class Price(val min: Long, val max: Long = min) {
    val isRange: Boolean get() = min != max

    /** Как в записи: «6000» или «10000-15000». */
    fun encode(): String = if (isRange) "$min-$max" else "$min"

    companion object {
        fun decode(text: String?): Price? {
            val parts = text?.split('-')?.map { it.toLongOrNull() } ?: return null
            if (parts.any { it == null }) return null
            return when (parts.size) {
                1 -> Price(parts[0]!!)
                2 -> Price(parts[0]!!, parts[1]!!).takeIf { it.min <= it.max }
                else -> null
            }
        }
    }
}

/** Фото желания: полное (до 1600 px) и миниатюра (320 px) — два файла на сервере (шаг 2.2а). */
data class WishPhoto(val full: FileRef, val thumb: FileRef) {
    fun encode(): String = "${full.encode()} ${thumb.encode()}"

    companion object {
        fun decode(text: String): WishPhoto? {
            val parts = text.trim().split(' ')
            if (parts.size != 2) return null
            return WishPhoto(FileRef.decode(parts[0]) ?: return null, FileRef.decode(parts[1]) ?: return null)
        }
    }
}

/**
 * Желание (02-gifts п. 2.2) — запись `wish` в области `wish:<человек>`. [position] — дробная позиция в
 * порядке важности (№1 — самое желанное). Название может быть пустым только у желания ребёнка из одного
 * фото (шаг 2.2): его допишут взрослые.
 */
data class Wish(
    val id: String,
    val title: String,
    val position: String,
    val price: Price? = null,
    val links: List<String> = emptyList(),
    val category: String? = null,
    val note: String? = null,
    val photos: List<WishPhoto> = emptyList(),
    /** Получено — с этого дня желание в «Исполнено» (шаг 2.6). */
    val done: LocalDate? = null,
    /** Автор тайной идеи ([GiftIdeas], шаг 2.7); у желания — null. */
    val ideaBy: String? = null,
)

/** Цена из поля ввода. */
sealed interface PriceInput {
    data class Ok(val price: Price?) : PriceInput

    data class Wrong(val message: String) : PriceInput
}

/** Желания: поля записи, порядок, цена и подписи (шаг 2.1). */
object Wishes {
    const val ENTITY = "wish"
    const val TITLE = "title"
    const val POSITION = "position"
    const val PRICE = "price"
    const val LINKS = "links"
    const val CATEGORY = "category"
    const val NOTE = "note"
    const val PHOTOS = "photos"
    const val DONE = "done"
    const val IDEA_BY = "idea_by"

    const val TITLE_MAX = 80
    const val NOTE_MAX = 200
    const val LINKS_MAX = 5
    const val PHOTOS_MAX = 5
    private const val PRICE_MAX = 100_000_000L

    const val TITLE_WRONG = "Напишите, что хочется — до 80 знаков"
    const val PRICE_WRONG = "Цена — числом: 6 000 или вилкой 10–15 тыс."

    /** Стартовые категории семьи (02-gifts п. 2.2). */
    val CATEGORIES = listOf("Вещи", "Техника", "Впечатления", "Красота и уход", "Дом", "Книги и хобби", "Сертификат", "Другое")

    /** Позиция записи, у которой её почему-то нет (пришла не вся): в конец списка. */
    private const val LAST = "z"

    /** Желание из полей записи; удалённые экранам не приходят. */
    fun parse(id: String, fields: Map<String, String?>): Wish = Wish(
        id = id,
        title = fields[TITLE].orEmpty(),
        position = fields[POSITION]?.takeIf(Positions::isValid) ?: LAST,
        price = Price.decode(fields[PRICE]),
        links = fields[LINKS]?.split('\n')?.filter { it.isNotBlank() }.orEmpty(),
        category = fields[CATEGORY]?.takeIf { it.isNotBlank() },
        note = fields[NOTE]?.takeIf { it.isNotBlank() },
        photos = fields[PHOTOS]?.split('\n')?.mapNotNull(WishPhoto::decode).orEmpty(),
        done = fields[DONE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        ideaBy = fields[IDEA_BY]?.takeIf { it.isNotBlank() },
    )

    fun fields(wish: Wish): Map<String, String?> = mapOf(
        TITLE to wish.title,
        POSITION to wish.position,
        PRICE to wish.price?.encode(),
        LINKS to wish.links.joinToString("\n").ifEmpty { null },
        CATEGORY to wish.category,
        NOTE to wish.note,
        PHOTOS to wish.photos.joinToString("\n") { it.encode() }.ifEmpty { null },
        DONE to wish.done?.toString(),
        IDEA_BY to wish.ideaBy,
    )

    /** Что записать: новое желание — все поля, изменённое — только изменённые. */
    fun changes(before: Wish?, after: Wish): Map<String, String?> {
        val now = fields(after)
        if (before == null) return now
        val was = fields(before)
        return now.filter { (field, value) -> was[field] != value }
    }

    /** По важности: по позиции, при равных — по id, у всех телефонов одинаково. */
    fun sorted(wishes: List<Wish>): List<Wish> = wishes.sortedWith { a, b -> Positions.compare(a.position, a.id, b.position, b.id) }

    /** Позиция нового желания — в конец списка [sorted]. */
    fun newPosition(sorted: List<Wish>): String = Positions.forIndex(sorted.map { it.position }, sorted.size)

    /** Новая позиция желания, которое перетащили с места [from] на место [to] в списке [sorted]. */
    fun moved(sorted: List<Wish>, from: Int, to: Int): String {
        val rest = sorted.toMutableList().apply { removeAt(from) }
        return Positions.forIndex(rest.map { it.position }, to)
    }

    /** Название: пробелы схлопнуты; пустое или длиннее [TITLE_MAX] — null. */
    fun title(text: String): String? = clean(text).takeIf { it.length in 1..TITLE_MAX }

    /** Заметка: пустая — null, длинная обрезается до [NOTE_MAX]. */
    fun note(text: String): String? = clean(text).take(NOTE_MAX).ifEmpty { null }

    /** Ссылки из поля: через пробел или с новой строки, похожие на адрес, без повторов, до [LINKS_MAX]. */
    fun links(text: String): List<String> =
        text.split(Regex("\\s+")).map { it.trim() }.filter { it.length in 4..2000 && '.' in it }.distinct().take(LINKS_MAX)

    /** Ссылки для поля ввода. */
    fun linksText(links: List<String>): String = links.joinToString(" ")

    /**
     * Цена из поля: «6000», «6 000», «6 000 ₽», «1,5 тыс», «10–15 тыс.», «10 000 – 15 000». Пустое — без цены.
     */
    fun price(text: String): PriceInput {
        var clean = text.lowercase().replace(Money.SPACE, ' ').replace(' ', ' ').trim()
        if (clean.isEmpty()) return PriceInput.Ok(null)
        clean = clean.removeSuffix("₽").removeSuffix("руб.").removeSuffix("руб").removeSuffix("р.").trim()
        val thousands = listOf("тыс.", "тыс", "т.", "к").firstOrNull { clean.endsWith(it) }
        if (thousands != null) clean = clean.removeSuffix(thousands).trim()
        val parts = clean.split('–', '—', '-').map { part ->
            part.replace(" ", "").replace(',', '.').toDoubleOrNull()?.let { it * if (thousands != null) 1000 else 1 }
        }
        if (parts.size !in 1..2 || parts.any { it == null || it < 0 || it > PRICE_MAX }) return PriceInput.Wrong(PRICE_WRONG)
        val price = Price(kotlin.math.round(parts.first()!!).toLong(), kotlin.math.round(parts.last()!!).toLong())
        return if (price.min > price.max) PriceInput.Wrong(PRICE_WRONG) else PriceInput.Ok(price)
    }

    /** «≈ 6 000 ₽», «10–15 тыс. ₽», «1 500–2 500 ₽». */
    fun priceText(price: Price): String = when {
        !price.isRange -> "≈ ${Money.rub(price.min)}"
        price.min >= 1000 && price.min % 1000 == 0L && price.max % 1000 == 0L ->
            "${price.min / 1000}–${price.max / 1000} тыс.${Money.SPACE}₽"
        else -> "${Money.group(price.min)}–${Money.rub(price.max)}"
    }

    /** Цена для поля ввода при правке: «6 000», «10–15 тыс.». */
    fun priceInput(price: Price?): String = when {
        price == null -> ""
        price.isRange && price.min >= 1000 && price.min % 1000 == 0L && price.max % 1000 == 0L -> "${price.min / 1000}–${price.max / 1000} тыс."
        price.isRange -> "${plain(price.min)}–${plain(price.max)}"
        else -> plain(price.min)
    }

    /** Подпись в списке: «≈ 6 000 ₽ · Дом»; ничего нет — null. */
    fun subtitle(wish: Wish): String? =
        listOfNotNull(wish.price?.let(::priceText), wish.category).joinToString(" · ").ifEmpty { null }

    /** Ссылка для браузера: «ozon.ru/…» → «https://ozon.ru/…»; с http(s) — как есть. */
    fun url(link: String): String =
        if (link.startsWith("https://", ignoreCase = true) || link.startsWith("http://", ignoreCase = true)) link else "https://$link"

    /** Желание без названия (ребёнок снял фото): у взрослых — «Новое», название допишут они (02-gifts п. 2.1). */
    fun isNew(wish: Wish): Boolean = wish.title.isEmpty()

    /** Название в списке: у желания ребёнка из одного фото его ещё нет. */
    fun shownTitle(wish: Wish): String = wish.title.ifEmpty { "Без названия" }

    /** Можно сохранить: есть название, а у ребёнка хватает и одного фото (02-gifts п. 2.2). */
    fun canSave(title: String?, photos: Int, child: Boolean): Boolean = title != null || child && photos > 0

    /** Ещё желанные — в списке; полученные — в «Исполнено», свежие сверху (шаг 2.6). */
    fun active(wishes: List<Wish>): List<Wish> = wishes.filter { it.done == null }

    fun fulfilled(wishes: List<Wish>): List<Wish> = wishes.filter { it.done != null }.sortedByDescending { it.done }

    /** «4 желания». */
    fun count(n: Int): String = Plural.count(n, "желание", "желания", "желаний")

    private fun plain(amount: Long) = Money.group(amount).replace(Money.SPACE, ' ')

    private fun clean(text: String) = text.trim().replace(Regex("\\s+"), " ")
}
