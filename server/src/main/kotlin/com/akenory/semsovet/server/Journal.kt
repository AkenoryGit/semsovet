package com.akenory.semsovet.server

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.Logged
import com.akenory.semsovet.core.sync.Scope
import java.sql.Connection
import java.sql.ResultSet

/**
 * Журнал правок в базе сервера (таблица `change_log`, architecture.md п. 3.3). Правка попадает сюда, только
 * если её пропустил [com.akenory.semsovet.core.sync.SyncRules.check] (шаг 1.9); номер журнала — номер выдачи.
 * Журнал — по семьям (шаг 1.8): области `family` и `menu` есть у каждой семьи, номера — общие.
 */
object Journal {
    /**
     * Ключ блокировки записи в журнал. Правки пишутся по одной транзакции за раз: иначе правка с номером 8
     * могла бы стать видна раньше правки с номером 7, телефон забрал бы 8 и больше не спросил бы о 7.
     */
    private const val APPEND_LOCK = 0x5E3_5011L

    /** Дописать принятые правки человека [author] семьи [family] одной транзакцией вызывающего: номера — по порядку. */
    fun append(c: Connection, family: String, author: String, changes: List<Change>): List<Long> {
        c.query("SELECT pg_advisory_xact_lock(?)", APPEND_LOCK) { }
        return changes.map { change ->
            c.query(
                "INSERT INTO change_log (family_id, scope, entity, record_id, field, value, hlc, author) VALUES (?, ?, ?, ?, ?, ?, ?, ?) RETURNING seq",
                family, change.scope.key, change.entity, change.id, change.field, change.value, change.hlc.encode(), author,
            ) { it.getLong(1) }.single()
        }
    }

    /**
     * Правки семьи [family] после номера [since] по порядку, не больше [limit]. Что из них видно телефону,
     * решает `SyncRules.pull`.
     */
    fun after(c: Connection, family: String, since: Long, limit: Int): List<Logged> =
        c.query("SELECT * FROM change_log WHERE family_id = ? AND seq > ? ORDER BY seq LIMIT ?", family, since, limit) {
            Logged(it.getLong("seq"), it.change())
        }

    /** Все правки области семьи по порядку — для догрузки области целиком. */
    fun scope(c: Connection, family: String, scope: Scope): List<Change> =
        c.query("SELECT * FROM change_log WHERE family_id = ? AND scope = ? ORDER BY seq", family, scope.key) { it.change() }

    /**
     * Стереть из журнала семьи всё о человеке [personId]: его желания, подарки ему и записи о нём в области
     * `family` (id записи профиля — id человека). Удаление аккаунта и «удалить данные» вышедшего (01-family п. 1.6).
     */
    fun forget(c: Connection, family: String, personId: String): Int = c.update(
        "DELETE FROM change_log WHERE family_id = ? AND (scope IN (?, ?) OR scope = ? AND record_id = ?)",
        family, Scope.wish(personId).key, Scope.gift(personId).key, Scope.Family.key, personId,
    )

    private fun ResultSet.change(): Change = Change(
        scope = Scope.parse(getString("scope")) ?: error("Неизвестная область в журнале: ${getString("scope")}"),
        entity = getString("entity"),
        id = getString("record_id"),
        field = getString("field"),
        value = getString("value"),
        hlc = Hlc.decode(getString("hlc")) ?: error("Испорченная метка в журнале: ${getString("hlc")}"),
    )
}
