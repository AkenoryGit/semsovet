package com.akenory.semsovet.core.gifts

import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.format.Plural
import kotlinx.datetime.LocalDate

/** Запись тайной области `gift:<человек>` как её хранит телефон: вид, номер, поля. */
data class SecretRecord(val entity: String, val id: String, val fields: Map<String, String?>)

/** Правка тайной записи: что записать в область получателя. */
data class SecretEdit(val entity: String, val id: String, val fields: Map<String, String?>)

/** Участник общего подарка: [amount] — сколько вносит, в рублях; не сказал — null. */
data class Share(val by: String, val amount: Long?)

data class GiftComment(val id: String, val by: String, val text: String, val at: Long)

/**
 * Тайное по одному желанию (02-gifts п. 2.3): кто голосует, кто взял на себя ([takerId]) или собирает общий
 * подарок ([group], начал [groupBy]), кто скидывается, куплено ли, комментарии по времени.
 */
data class WishSecret(
    val voters: List<String> = emptyList(),
    val takerId: String? = null,
    val group: Boolean = false,
    val groupBy: String? = null,
    val shares: List<Share> = emptyList(),
    val bought: Boolean = false,
    val boughtBy: String? = null,
    /** Когда отметили «куплено», мс. */
    val boughtAt: Long? = null,
    val comments: List<GiftComment> = emptyList(),
)

/**
 * Тайное: голоса, бронь, «скидываемся», комментарии, «куплено» (02-gifts п. 2.3, шаг 2.4). Всё живёт в области
 * `gift:<получатель>` — сервер не отдаёт её получателю вовсе (`FamilyAccess.canSee`). Свой голос и своя доля —
 * отдельные записи человека: их правит только он, поэтому одновременные правки разных людей не спорят. Бронь и
 * «куплено» — одна запись на желание (номер — номер желания): кто последний, тот и прав.
 */
object GiftSecrets {
    const val VOTE_ENTITY = "vote"
    const val BOOKING_ENTITY = "booking"
    const val SHARE_ENTITY = "pool_share"
    const val COMMENT_ENTITY = "gift_comment"
    const val PURCHASE_ENTITY = "purchase"

    /** Бюджет повода (шаг 2.6): номер записи — номер повода (`ImportantDate.id`), в области получателя. */
    const val BUDGET_ENTITY = "occasion_budget"
    val ENTITIES = listOf(VOTE_ENTITY, BOOKING_ENTITY, SHARE_ENTITY, COMMENT_ENTITY, PURCHASE_ENTITY, BUDGET_ENTITY)

    const val COMMENT_MAX = 200
    const val COMMENT_WRONG = "Комментарий — до 200 знаков"

    private const val F_WISH = "wish"
    private const val F_BY = "by"
    private const val F_ON = "on"
    private const val F_GROUP = "group"
    private const val F_AMOUNT = "amount"
    private const val F_TEXT = "text"
    private const val F_AT = "at"
    private const val YES = "true"
    private const val NO = "false"

    /** Тайное по желаниям: номер желания → что о нём известно. */
    fun parse(records: List<SecretRecord>): Map<String, WishSecret> {
        val result = mutableMapOf<String, WishSecret>()
        fun update(wishId: String?, change: (WishSecret) -> WishSecret) {
            if (wishId.isNullOrEmpty()) return
            result[wishId] = change(result[wishId] ?: WishSecret())
        }
        records.filter { it.entity == VOTE_ENTITY && it.fields[F_ON] == YES }.forEach { r ->
            val by = r.fields[F_BY] ?: return@forEach
            update(r.fields[F_WISH]) { if (by in it.voters) it else it.copy(voters = it.voters + by) }
        }
        records.filter { it.entity == BOOKING_ENTITY }.forEach { r ->
            val by = r.fields[F_BY]?.takeIf { it.isNotEmpty() }
            val group = r.fields[F_GROUP] == YES
            update(r.id) { it.copy(takerId = by.takeIf { !group }, group = group, groupBy = by.takeIf { group }) }
        }
        records.filter { it.entity == SHARE_ENTITY && it.fields[F_ON] == YES }.forEach { r ->
            val by = r.fields[F_BY] ?: return@forEach
            val amount = r.fields[F_AMOUNT]?.toLongOrNull()
            update(r.fields[F_WISH]) { s -> if (s.shares.any { it.by == by }) s else s.copy(shares = s.shares + Share(by, amount)) }
        }
        records.filter { it.entity == PURCHASE_ENTITY && it.fields[F_ON] == YES }.forEach { r ->
            update(r.id) { it.copy(bought = true, boughtBy = r.fields[F_BY], boughtAt = r.fields[F_AT]?.toLongOrNull()) }
        }
        records.filter { it.entity == COMMENT_ENTITY }.forEach { r ->
            val by = r.fields[F_BY] ?: return@forEach
            val text = r.fields[F_TEXT]?.takeIf { it.isNotBlank() } ?: return@forEach
            val at = r.fields[F_AT]?.toLongOrNull() ?: 0
            update(r.fields[F_WISH]) { it.copy(comments = (it.comments + GiftComment(r.id, by, text, at)).sortedWith(compareBy({ c -> c.at }, { c -> c.id }))) }
        }
        // Общий подарок отменили — доли без него не показываем.
        return result.mapValues { (_, s) -> if (s.group) s else s.copy(shares = emptyList()) }
    }

    /** Голос [me] за желание: первый раз — своя запись ([newId]), дальше — её же меняем. */
    fun vote(records: List<SecretRecord>, wishId: String, me: String, on: Boolean, newId: () -> String): List<SecretEdit> =
        own(records, VOTE_ENTITY, wishId, me, newId) { mapOf(F_WISH to wishId, F_BY to me, F_ON to if (on) YES else NO) }

    /** «Беру на себя». */
    fun take(wishId: String, me: String): SecretEdit = SecretEdit(BOOKING_ENTITY, wishId, mapOf(F_BY to me, F_GROUP to NO))

    /** Снять бронь или отменить общий подарок. */
    fun release(wishId: String): SecretEdit = SecretEdit(BOOKING_ENTITY, wishId, mapOf(F_BY to null, F_GROUP to NO))

    /** «Скидываемся»: общий подарок, начавший — первый участник. */
    fun startGroup(records: List<SecretRecord>, wishId: String, me: String, newId: () -> String): List<SecretEdit> =
        listOf(SecretEdit(BOOKING_ENTITY, wishId, mapOf(F_BY to me, F_GROUP to YES))) + share(records, wishId, me, null, newId)

    /** Участвую в общем подарке и вношу [amount] ₽ (не сказал — null). */
    fun share(records: List<SecretRecord>, wishId: String, me: String, amount: Long?, newId: () -> String): List<SecretEdit> =
        own(records, SHARE_ENTITY, wishId, me, newId) { mapOf(F_WISH to wishId, F_BY to me, F_ON to YES, F_AMOUNT to amount?.toString()) }

    /** Выйти из общего подарка. */
    fun leave(records: List<SecretRecord>, wishId: String, me: String): List<SecretEdit> =
        mine(records, SHARE_ENTITY, wishId, me).map { SecretEdit(SHARE_ENTITY, it.id, mapOf(F_ON to NO)) }

    /** «Куплено» в [now] — или снять отметку. */
    fun bought(wishId: String, me: String, on: Boolean, now: Long = 0): SecretEdit =
        SecretEdit(PURCHASE_ENTITY, wishId, mapOf(F_BY to me, F_ON to if (on) YES else NO, F_AT to now.toString()))

    /** Бюджеты поводов: номер повода → рубли. */
    fun budgets(records: List<SecretRecord>): Map<String, Long> =
        records.filter { it.entity == BUDGET_ENTITY }.mapNotNull { r -> r.fields[F_AMOUNT]?.toLongOrNull()?.takeIf { it > 0 }?.let { r.id to it } }.toMap()

    /** Бюджет повода; null — снять. */
    fun budget(occasionId: String, amount: Long?): SecretEdit = SecretEdit(BUDGET_ENTITY, occasionId, mapOf(F_AMOUNT to amount?.toString()))

    /** «бюджет до 15 000 ₽». */
    fun budgetText(amount: Long): String = "бюджет до ${Money.rub(amount)}"

    /**
     * Куплено до повода, который уже прошёл, — «Подарено» (02-gifts п. 2.4). [boughtDay] — день отметки,
     * [occasion] — день последнего прошедшего повода получателя.
     */
    fun gifted(secret: WishSecret?, boughtDay: LocalDate?, occasion: LocalDate?): Boolean =
        secret?.bought == true && boughtDay != null && occasion != null && boughtDay <= occasion

    /** Комментарий; пустой или длиннее [COMMENT_MAX] — null. */
    fun comment(wishId: String, me: String, text: String, now: Long, id: String): SecretEdit? {
        val clean = text.trim().replace(Regex("\\s+"), " ").takeIf { it.length in 1..COMMENT_MAX } ?: return null
        return SecretEdit(COMMENT_ENTITY, id, mapOf(F_WISH to wishId, F_BY to me, F_TEXT to clean, F_AT to now.toString()))
    }

    /** Отметить «куплено» может тот, кто взял на себя, а в общем подарке — любой участник. */
    fun canMarkBought(secret: WishSecret, me: String): Boolean =
        secret.takerId == me || secret.group && secret.shares.any { it.by == me }

    /** Собрано на общий подарок, ₽. */
    fun collected(secret: WishSecret): Long = secret.shares.sumOf { it.amount ?: 0 }

    /** «Скидываются: 3 000 из 5 000 ₽», без цены — «Скидываются: собрано 3 000 ₽», без сумм — «Скидываются: 2 человека». */
    fun poolText(secret: WishSecret, price: Price?): String {
        val sum = collected(secret)
        return when {
            sum == 0L -> "Скидываются: ${Plural.count(secret.shares.size, "человек", "человека", "человек")}"
            price != null -> "Скидываются: ${Money.group(sum)} из ${Money.rub(price.max)}"
            else -> "Скидываются: собрано ${Money.rub(sum)}"
        }
    }

    /**
     * Строка в карточке чужого списка: «Куплено», «Берёт Паша», «Скидываются: …»; голоса — числом отдельно.
     * [me] — кто смотрит, [name] — имя по номеру человека.
     */
    fun status(secret: WishSecret?, price: Price?, me: String?, gifted: Boolean = false, name: (String) -> String): String? = when {
        secret == null -> null
        gifted -> "Подарено"
        secret.bought -> "Куплено"
        secret.takerId != null && secret.takerId == me -> "Вы берёте на себя"
        secret.takerId != null -> "Берёт ${name(secret.takerId)}"
        secret.group -> poolText(secret, price)
        else -> null
    }

    /** «3 голоса». */
    fun votesText(n: Int): String = Plural.count(n, "голос", "голоса", "голосов")

    /** Голосовал ли [me] хоть за одно желание в этом списке — для «Вы ещё не голосовали». */
    fun hasVoted(secrets: Map<String, WishSecret>, me: String): Boolean = secrets.values.any { me in it.voters }

    private fun mine(records: List<SecretRecord>, entity: String, wishId: String, me: String) =
        records.filter { it.entity == entity && it.fields[F_WISH] == wishId && it.fields[F_BY] == me }

    private fun own(records: List<SecretRecord>, entity: String, wishId: String, me: String, newId: () -> String, fields: () -> Map<String, String?>): List<SecretEdit> {
        val existing = mine(records, entity, wishId, me)
        // Два своих телефона без сети могли завести по записи: меняем обе.
        return if (existing.isEmpty()) listOf(SecretEdit(entity, newId(), fields())) else existing.map { SecretEdit(entity, it.id, fields()) }
    }
}
