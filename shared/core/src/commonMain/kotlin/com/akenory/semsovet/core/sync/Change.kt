package com.akenory.semsovet.core.sync

/** Запись: область, вид и идентификатор. Область у записи не меняется: та же запись в другой области — другая запись. */
data class RecordKey(val scope: Scope, val entity: String, val id: String) {
    override fun toString(): String = "$scope/$entity/$id"
}

/**
 * Одна правка одного поля записи — единица журнала и обмена (architecture.md п. 3.3).
 *
 * [value] — значение поля текстом (JSON — с шага 1.9), `null` — поле очищено. Удаление мягкое: поле
 * [DELETED] со значением [TRUE_TEXT]; остальные поля остаются, поэтому семья может показать «удалено из списка»
 * у забронированного желания (02-gifts п. 2.6).
 */
data class Change(
    val scope: Scope,
    val entity: String,
    val id: String,
    val field: String,
    val value: String?,
    val hlc: Hlc,
) {
    val record: RecordKey get() = RecordKey(scope, entity, id)

    companion object {
        const val DELETED = "deleted"
        const val TRUE_TEXT = "true"

        /** Имя поля: латиница в нижнем регистре, цифры и «_», до 64 знаков. */
        fun isValidField(field: String): Boolean =
            field.length in 1..64 && field.all { it in 'a'..'z' || it in '0'..'9' || it == '_' }
    }
}

/** Значение поля и метка правки, которая его поставила. */
data class FieldValue(val value: String?, val hlc: Hlc)

/** Слияние правок: у каждого поля побеждает правка с большей меткой. Разные поля не спорят. */
object Merge {
    /** Пришедшая правка [incoming] заменяет хранящуюся [stored]? Равная метка — та же правка второй раз. */
    fun wins(incoming: Hlc, stored: Hlc?): Boolean = stored == null || incoming > stored
}

/**
 * Записи после слияния всех известных правок — эталон того, что должно получиться в базе телефона
 * и на сервере. Порядок прихода правок не важен: результат один и тот же, повтор правки ничего не меняет.
 */
class MergedState {
    private val records = mutableMapOf<RecordKey, MutableMap<String, FieldValue>>()

    /** Применить правку; `true` — значение поля изменилось. */
    fun apply(change: Change): Boolean {
        val fields = records.getOrPut(change.record) { mutableMapOf() }
        if (!Merge.wins(change.hlc, fields[change.field]?.hlc)) return false
        fields[change.field] = FieldValue(change.value, change.hlc)
        return true
    }

    fun applyAll(changes: Iterable<Change>) = changes.forEach { apply(it) }

    fun record(key: RecordKey): Map<String, FieldValue>? = records[key]

    fun isDeleted(key: RecordKey): Boolean = records[key]?.get(Change.DELETED)?.value == Change.TRUE_TEXT

    val scopes: Set<Scope> get() = records.keys.mapTo(mutableSetOf()) { it.scope }

    /** Стереть область целиком — доступ к ней забрали (architecture.md п. 3.2). */
    fun dropScope(scope: Scope) {
        records.keys.removeAll { it.scope == scope }
    }

    /** Записи области: запись → поле → значение. Для сравнения телефонов с сервером. */
    fun snapshot(scope: Scope): Map<RecordKey, Map<String, String?>> =
        records.filterKeys { it.scope == scope }.mapValues { (_, fields) -> fields.mapValues { it.value.value } }
}
