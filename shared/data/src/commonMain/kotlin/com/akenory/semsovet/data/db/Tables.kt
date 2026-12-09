package com.akenory.semsovet.data.db

import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * Поле записи после слияния (architecture.md п. 3.3): значение и метка правки, которая его поставила.
 *
 * Все записи всех разделов лежат в одной таблице по полям — так же, как они приходят с сервера. Новый вид
 * записи (желание, товар, рецепт) не меняет таблиц базы, а стереть закрытую область — один запрос.
 * Ключ начинается с области и вида, поэтому выборка «все желания Ани» идёт по ключу, без отдельного индекса.
 * [hlc] — метка строкой ([com.akenory.semsovet.core.sync.Hlc.encode]): строки сортируются так же, как метки.
 */
@Entity(tableName = "field", primaryKeys = ["scope", "entity", "id", "field"])
data class FieldRow(
    val scope: String,
    val entity: String,
    val id: String,
    val field: String,
    val value: String?,
    val hlc: String,
)

/**
 * Очередь отправки: свои правки, которых сервер ещё не принял. На поле — одна строка: новая правка того же
 * поля заменяет прежнюю, и на сервер уходит только последнее значение. Отправленная строка удаляется, только
 * если её метка не сменилась, пока шла отправка.
 */
@Entity(tableName = "outbox", primaryKeys = ["scope", "entity", "id", "field"])
data class OutboxRow(
    val scope: String,
    val entity: String,
    val id: String,
    val field: String,
    val value: String?,
    val hlc: String,
)

/** Области, о которых телефон знает: по ним он видит, что доступ дали или забрали (architecture.md п. 3.2). */
@Entity(tableName = "known_scope")
data class KnownScopeRow(@PrimaryKey val scope: String)

/** Служебные отметки обмена: имя телефона, последняя метка часов, номер выдачи. Ключи — [Settings]. */
@Entity(tableName = "setting")
data class SettingRow(@PrimaryKey val key: String, val value: String)

internal object Settings {
    /** Имя телефона в метках правок, создаётся при первом открытии базы. */
    const val NODE = "node"

    /** Последняя метка часов: после перезапуска часы продолжают с неё и не уходят назад. */
    const val CLOCK = "clock"

    /** Номер последней полученной правки журнала сервера. */
    const val CURSOR = "cursor"

    /** Что уже показано уведомлениями о новом (шаг 1.9г). */
    const val NOTICES = "notices"

    /** Первый обмен прошёл: с этого момента новые области догружаются целиком. */
    const val SYNCED = "synced"
}
