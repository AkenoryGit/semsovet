package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Entities
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.HlcClock
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.sync.RecordKey
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.db.FieldRow
import com.akenory.semsovet.data.db.OutboxRow
import com.akenory.semsovet.data.db.SemsovetDatabase
import com.akenory.semsovet.data.db.SettingRow
import com.akenory.semsovet.data.db.Settings
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Запись для экранов: поля после слияния. Удалённые записи экранам не отдаются. */
data class Record(val key: RecordKey, val fields: Map<String, String?>) {
    val id: String get() = key.id
    operator fun get(field: String): String? = fields[field]
}

/**
 * Данные телефона поверх базы: правки разделов, очередь отправки и всё, что нужно обмену ([PhoneSync]).
 * Работает так же, как `VirtualPhone` в тестах `shared/core`, только на настоящей базе: перезапуск
 * приложения ничего не теряет, а часы продолжают с последней метки.
 */
class LocalStore private constructor(private val db: SemsovetDatabase, private val clock: HlcClock, val node: String) {
    private val dao = db.store()

    /** Часы меняются и сохраняются по одному: правки с экрана и обмен идут одновременно. */
    private val lock = Mutex()

    /**
     * Правка записи: каждое поле — своя правка со своей меткой, все вместе и сразу в очередь отправки.
     * Значение `null` очищает поле.
     */
    suspend fun edit(scope: Scope, entity: String, id: String, values: Map<String, String?>) {
        require(Entities.scopeKindOf(entity) == scope.kind) { "Вид $entity не живёт в области ${scope.key}" }
        require(values.isNotEmpty() && values.keys.all(Change::isValidField)) { "Имена полей: ${values.keys}" }
        lock.withLock {
            val rows = values.map { (field, value) -> FieldRow(scope.key, entity, id, field, value, clock.tick().encode()) }
            dao.writeOwn(rows, clock.last.encode())
        }
    }

    /** Удаление мягкое: запись помечается удалённой, поля остаются (architecture.md п. 3.3). */
    suspend fun delete(scope: Scope, entity: String, id: String) = edit(scope, entity, id, mapOf(Change.DELETED to Change.TRUE_TEXT))

    /** Живые записи вида [entity] в области [scope] — экран обновляется сам после каждой правки и обмена. */
    fun observe(scope: Scope, entity: String): Flow<List<Record>> = dao.observeFields(scope.key, entity).map { records(scope, it) }

    suspend fun records(scope: Scope, entity: String): List<Record> = records(scope, dao.fields(scope.key, entity))

    /** Сколько правок ждёт отправки. */
    fun observePending(): Flow<Int> = dao.observePending()

    // Для обмена

    /** Следующая пачка своих правок для сервера: по одной на поле, сначала давние. */
    internal suspend fun pending(limit: Int): List<Change> = dao.outbox(limit).map { it.toChange() }

    /** Сервер правки принял или отклонил: из очереди они уходят в обоих случаях. */
    internal suspend fun sent(changes: List<Change>) = dao.removeSent(changes.map { it.toOutbox() })

    /** Страница выдачи: правки и новый номер выдачи — вместе. */
    internal suspend fun receivePage(changes: List<Change>, next: Long) = receive(changes, next)

    /** Область целиком — доступ к ней только что дали. */
    internal suspend fun receiveScope(changes: List<Change>) = receive(changes, cursor = null)

    private suspend fun receive(changes: List<Change>, cursor: Long?) = lock.withLock {
        changes.forEach { clock.receive(it.hlc) }
        dao.writeReceived(changes.map { it.toRow() }, clock.last.encode(), cursor)
    }

    internal suspend fun cursor(): Long = dao.setting(Settings.CURSOR)?.toLongOrNull() ?: 0L

    internal suspend fun synced(): Boolean = dao.setting(Settings.SYNCED) != null

    /** Что телефон уже показал уведомлениями (шаг 1.9г, `Notices.encode`); стирается вместе с базой. */
    internal suspend fun notices(): String? = dao.setting(Settings.NOTICES)

    internal suspend fun setNotices(text: String) = dao.putSetting(SettingRow(Settings.NOTICES, text))

    internal suspend fun knownScopes(): Set<Scope> = dao.knownScopes().mapNotNullTo(mutableSetOf(), Scope::parse)

    /** Стереть области [drop] вместе с неотправленными правками в них и запомнить видимые [known]. */
    internal suspend fun replaceScopes(drop: Set<Scope>, known: Set<Scope>) =
        dao.replaceScopes(drop.mapTo(mutableSetOf()) { it.key }, known.mapTo(mutableSetOf()) { it.key })

    /** Области, записи которых лежат в базе. */
    suspend fun storedScopes(): Set<Scope> = dao.storedScopes().mapNotNullTo(mutableSetOf(), Scope::parse)

    /** Все записи области вместе с удалёнными: запись → поле → значение. Для сверки с сервером в тестах. */
    suspend fun snapshot(scope: Scope): Map<RecordKey, Map<String, String?>> =
        dao.scopeFields(scope.key).groupBy({ RecordKey(scope, it.entity, it.id) }, { it.field to it.value }).mapValues { it.value.toMap() }

    private fun records(scope: Scope, rows: List<FieldRow>): List<Record> =
        rows.groupBy { it.id }
            .map { (id, fields) -> Record(RecordKey(scope, fields.first().entity, id), fields.associate { it.field to it.value }) }
            .filter { it[Change.DELETED] != Change.TRUE_TEXT }

    companion object {
        /** Открыть данные телефона: при первом запуске телефон получает своё имя для меток правок. */
        suspend fun open(db: SemsovetDatabase, now: () -> Long = { Clock.System.now().toEpochMilliseconds() }): LocalStore {
            val dao = db.store()
            val node = dao.setting(Settings.NODE) ?: Ids.newNode().also { dao.putSetting(SettingRow(Settings.NODE, it)) }
            val last = dao.setting(Settings.CLOCK)?.let(Hlc::decode)
            return LocalStore(db, HlcClock(node, now, last), node)
        }
    }
}

private fun Change.toRow() = FieldRow(scope.key, entity, id, field, value, hlc.encode())

private fun Change.toOutbox() = OutboxRow(scope.key, entity, id, field, value, hlc.encode())

private fun OutboxRow.toChange() = Change(Scope.parse(scope)!!, entity, id, field, value, Hlc.decode(hlc)!!)
