package com.akenory.semsovet.data.db

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import androidx.room3.Upsert
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Merge
import kotlinx.coroutines.flow.Flow

/**
 * Записи, очередь отправки и отметки обмена. Решения «чья правка новее» — в `shared/core` ([Merge]),
 * здесь только чтение и запись. Всё, что должно случиться вместе, — одной транзакцией.
 */
@Dao
abstract class StoreDao {

    // Записи

    @Query("SELECT * FROM field WHERE scope = :scope AND entity = :entity AND id = :id AND field = :field")
    abstract suspend fun field(scope: String, entity: String, id: String, field: String): FieldRow?

    @Query("SELECT * FROM field WHERE scope = :scope AND entity = :entity ORDER BY id, field")
    abstract fun observeFields(scope: String, entity: String): Flow<List<FieldRow>>

    @Query("SELECT * FROM field WHERE scope = :scope AND entity = :entity ORDER BY id, field")
    abstract suspend fun fields(scope: String, entity: String): List<FieldRow>

    @Query("SELECT * FROM field WHERE scope = :scope ORDER BY entity, id, field")
    abstract suspend fun scopeFields(scope: String): List<FieldRow>

    @Query("SELECT DISTINCT scope FROM field ORDER BY scope")
    abstract suspend fun storedScopes(): List<String>

    @Upsert
    abstract suspend fun upsertField(row: FieldRow)

    @Query("DELETE FROM field WHERE scope = :scope")
    abstract suspend fun deleteScopeFields(scope: String)

    // Очередь отправки

    @Upsert
    abstract suspend fun upsertOutbox(row: OutboxRow)

    /** Следующая пачка: сначала давние правки. */
    @Query("SELECT * FROM outbox ORDER BY hlc LIMIT :limit")
    abstract suspend fun outbox(limit: Int): List<OutboxRow>

    @Query("SELECT COUNT(*) FROM outbox")
    abstract fun observePending(): Flow<Int>

    @Query("DELETE FROM outbox WHERE scope = :scope AND entity = :entity AND id = :id AND field = :field AND hlc = :hlc")
    abstract suspend fun deleteSent(scope: String, entity: String, id: String, field: String, hlc: String)

    @Query("DELETE FROM outbox WHERE scope = :scope")
    abstract suspend fun deleteScopeOutbox(scope: String)

    // Области и отметки

    @Query("SELECT scope FROM known_scope ORDER BY scope")
    abstract suspend fun knownScopes(): List<String>

    @Query("DELETE FROM known_scope")
    abstract suspend fun clearKnownScopes()

    @Upsert
    abstract suspend fun upsertKnownScopes(rows: List<KnownScopeRow>)

    @Query("SELECT value FROM setting WHERE `key` = :key")
    abstract suspend fun setting(key: String): String?

    @Upsert
    abstract suspend fun putSetting(row: SettingRow)

    // Вместе, одной транзакцией

    /** Свои правки: в записи и в очередь отправки, вместе с меткой часов. */
    @Transaction
    open suspend fun writeOwn(rows: List<FieldRow>, clock: String) {
        rows.forEach { row ->
            upsertField(row)
            upsertOutbox(OutboxRow(row.scope, row.entity, row.id, row.field, row.value, row.hlc))
        }
        putSetting(SettingRow(Settings.CLOCK, clock))
    }

    /**
     * Чужие правки: поле меняется, только если пришедшая метка новее хранящейся. Страница выдачи
     * и номер выдачи [cursor] пишутся вместе: оборвался обмен — страница придёт ещё раз целиком.
     */
    @Transaction
    open suspend fun writeReceived(rows: List<FieldRow>, clock: String, cursor: Long?) {
        rows.forEach { row ->
            val stored = field(row.scope, row.entity, row.id, row.field)?.hlc?.let(Hlc::decode)
            if (Merge.wins(Hlc.decode(row.hlc)!!, stored)) upsertField(row)
        }
        putSetting(SettingRow(Settings.CLOCK, clock))
        if (cursor != null) putSetting(SettingRow(Settings.CURSOR, cursor.toString()))
    }

    /** Сервер принял правки: убрать их из очереди, если поле не правили ещё раз, пока шла отправка. */
    @Transaction
    open suspend fun removeSent(rows: List<OutboxRow>) {
        rows.forEach { deleteSent(it.scope, it.entity, it.id, it.field, it.hlc) }
    }

    /** Области после выдачи: закрытые стереть вместе с неотправленным, запомнить видимые. */
    @Transaction
    open suspend fun replaceScopes(drop: Set<String>, known: Set<String>) {
        drop.forEach {
            deleteScopeFields(it)
            deleteScopeOutbox(it)
        }
        clearKnownScopes()
        upsertKnownScopes(known.map(::KnownScopeRow))
        putSetting(SettingRow(Settings.SYNCED, "1"))
    }
}
