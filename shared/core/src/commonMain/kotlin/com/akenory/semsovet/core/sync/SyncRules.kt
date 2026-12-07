package com.akenory.semsovet.core.sync

/** Правка в журнале сервера под своим номером. Номера идут по порядку внутри семьи. */
data class Logged(val seq: Long, val change: Change)

/** Почему сервер не принял правку. */
enum class Rejection {
    /** Неизвестный вид записи. */
    UNKNOWN_ENTITY,

    /** Вид записи не из этой области (например, голос в списке желаний). */
    WRONG_SCOPE,

    /** Неверное имя поля или идентификатор. */
    BAD_FIELD,

    /** Писать в эту область нельзя: не видна, чужой список, доступ забрали. */
    NO_ACCESS,

    /** Часы телефона спешат больше чем на [SyncRules.MAX_AHEAD_MS]. */
    CLOCK_AHEAD,
}

/** Ответ сервера на отправку: сколько принято и что отклонено. */
data class PushResult(val accepted: Int, val rejected: List<Pair<Change, Rejection>>)

/**
 * Страница выдачи: правки после номера, который телефон уже видел, только из видимых ему областей.
 * [next] — номер, с которого спрашивать дальше (последний просмотренный, даже если правка с ним не видна).
 * [visible] — какие области видны телефону сейчас: по ним он догружает новые и стирает закрытые.
 */
data class PullPage(val changes: List<Change>, val next: Long, val hasMore: Boolean, val visible: Set<Scope>)

/** Что телефону сделать с областями после выдачи: догрузить целиком и стереть. */
data class ScopeDiff(val added: Set<Scope>, val removed: Set<Scope>)

/** Правила обмена — одни для сервера и телефона (architecture.md п. 3). */
object SyncRules {
    /** Правок в одной отправке, не больше. */
    const val PUSH_MAX = 500

    /** Правок на странице выдачи, не больше. */
    const val PULL_MAX = 1000

    /** Часы телефона могут спешать не больше чем на час; дальше сервер правки не принимает. */
    const val MAX_AHEAD_MS: Long = 60 * 60 * 1000L

    /** Длина значения поля, не больше (запись сейфа — одним полем; файлы идут отдельно, п. 4). */
    const val VALUE_MAX = 64 * 1024

    /**
     * Проверка правки от человека [writerId] на сервере. `null` — правку можно принять.
     * [serverNow] — время сервера в миллисекундах.
     */
    fun check(change: Change, writerId: String, access: FamilyAccess, serverNow: Long): Rejection? {
        val kind = Entities.scopeKindOf(change.entity) ?: return Rejection.UNKNOWN_ENTITY
        return when {
            kind != change.scope.kind -> Rejection.WRONG_SCOPE
            !Scope.isValidId(change.id) || !Change.isValidField(change.field) ||
                (change.value?.length ?: 0) > VALUE_MAX -> Rejection.BAD_FIELD
            !access.canWrite(writerId, change.scope) -> Rejection.NO_ACCESS
            change.hlc.wallMs > serverNow + MAX_AHEAD_MS -> Rejection.CLOCK_AHEAD
            else -> null
        }
    }

    /**
     * Выдача человеку [viewerId] из журнала [log] (по возрастанию номеров) после номера [since]:
     * только видимые области, не больше [limit] правок.
     */
    fun pull(log: List<Logged>, viewerId: String, access: FamilyAccess, since: Long, limit: Int = PULL_MAX): PullPage {
        val picked = mutableListOf<Change>()
        var next = since
        var hasMore = false
        for (entry in log) {
            if (entry.seq <= since) continue
            if (picked.size == limit) {
                hasMore = true
                break
            }
            next = entry.seq
            if (access.canSee(viewerId, entry.change.scope)) picked += entry.change
        }
        return PullPage(picked, next, hasMore, access.visibleScopes(viewerId))
    }

    /** Одна отправка, байт, не больше: сервер принимает до 4 МБ, запас — на JSON и кириллицу. */
    const val PUSH_BYTES = 2 * 1024 * 1024

    /**
     * Сколько правок из начала очереди [pending] уйдёт одной отправкой: не больше [PUSH_MAX] и примерно
     * [maxBytes] байт (знак — до 3 байт в JSON). Хотя бы одна — даже самая большая запись сейфа помещается.
     */
    fun pushBatch(pending: List<Change>, maxBytes: Int = PUSH_BYTES): List<Change> {
        var bytes = 0L
        var count = 0
        for (change in pending.take(PUSH_MAX)) {
            bytes += 3L * (change.value?.length ?: 0) + 256
            if (count > 0 && bytes > maxBytes) break
            count++
        }
        return pending.take(count)
    }

    /**
     * Очередь отправки телефона: из нескольких правок одного поля уходит последняя, по порядку меток.
     * Так сто нажатий «+1» без сети уходят одной правкой.
     */
    fun compact(pending: List<Change>): List<Change> =
        pending.groupBy { it.record to it.field }
            .map { (_, changes) -> changes.maxBy { it.hlc } }
            .sortedBy { it.hlc }

    /**
     * Какие области телефону догрузить и какие стереть, когда он знал [known], а теперь видны [visible].
     * Первый обмен (телефон ещё ничего не знал) догружать нечего — выдача с нуля и так приносит всё.
     */
    fun scopeDiff(known: Set<Scope>, visible: Set<Scope>, firstSync: Boolean): ScopeDiff =
        if (firstSync) ScopeDiff(emptySet(), emptySet()) else ScopeDiff(visible - known, known - visible)
}
