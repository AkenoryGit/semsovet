package com.akenory.semsovet.core.wire

import kotlinx.datetime.LocalDate
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.serialization.Serializable

@Serializable
enum class Urgency(val label: String) {
    NOW("Срочно"), SOON("В ближайшее время"), PLAN("Планово"), LATER("Может подождать"), WATCH("Наблюдать")
}

@Serializable
enum class ServiceKind(val label: String) {
    NOTE("Заметка"), SERVICE("ТО"), REPAIR("Ремонт"), CHECK("Осмотр"), ISSUE("Проблема"),
    TIRES("Шиномонтаж"), PARTS("Запчасти"), DOCUMENT("Документ")
}

@Serializable
data class ServiceEntry(
    val id: String,
    val title: String,
    val date: String,
    val kind: ServiceKind = ServiceKind.NOTE,
    val details: String = "",
    val km: Int? = null,
    val cost: Long? = null, // копейки
    val source: String? = null,
    val photo: Boolean = false,
    val author: String = "",
    val extraPhotos: Int = 0,
    val completedTask: String? = null,
)

@Serializable
data class GarageTask(
    val id: String,
    val title: String,
    val priority: Urgency = Urgency.PLAN,
    val estimate: Long? = null,
    val due: String? = null,
    val atKm: Int? = null,
    val assigned: String? = null,
    val everyKm: Int? = null,
    val everyMonths: Int? = null,
    val source: String? = null,
) {
    fun reached(today: String, km: Int) = (due != null && today >= due) || (atKm != null && km >= atKm)
}

@Serializable
data class Car(
    val id: String,
    val owner: String,
    val name: String,
    val km: Int = 0,
    val info: String = "",
    val everyone: Boolean = false,
    val readers: Set<String> = emptySet(),
    val editors: Set<String> = emptySet(),
    val entries: List<ServiceEntry> = emptyList(),
    val tasks: List<GarageTask> = emptyList(),
    val version: Long = 0,
    val cover: Boolean = false,
    val make: String = "", val model: String = "", val year: Int? = null,
    val plate: String = "", val vin: String = "", val engine: String = "",
    val body: String = "", val paint: Int? = null,
) {
    fun edits(person: String) = person == owner || person in editors
    fun sees(person: String) = everyone || edits(person) || person in readers
    fun sameAccess(other: Car) = owner == other.owner && everyone == other.everyone &&
        readers == other.readers && editors == other.editors

    fun record(entry: ServiceEntry, completed: String? = null): Car {
        require(entries.none { it.id == entry.id })
        require(completed == null || tasks.any { it.id == completed })
        val recurring = tasks.find { it.id == completed && (it.everyKm != null || it.everyMonths != null) }
        val followUp = recurring?.copy(
            id = com.akenory.semsovet.core.sync.Ids.newId(),
            source = entry.id,
            atKm = recurring.everyKm?.let { (entry.km ?: km) + it },
            due = recurring.everyMonths?.let { LocalDate.parse(entry.date).plus(it, DateTimeUnit.MONTH).toString() },
        )
        return copy(
            km = maxOf(km, entry.km ?: 0),
            entries = entries + entry.copy(completedTask = completed),
            tasks = tasks.filterNot { it.id == completed } + listOfNotNull(followUp),
        )
    }

    fun spent(period: String = "") = entries.filter { it.date.startsWith(period) }.sumOf { it.cost ?: 0L }
    fun planned() = tasks.sumOf { it.estimate ?: 0L }
    fun ordered() = tasks.sortedBy { it.priority }
    fun alerts(today: String) = tasks.filter { it.priority == Urgency.NOW || it.reached(today, km) }

    fun valid(): Boolean {
        fun date(value: String) = value.length == 10 && runCatching { LocalDate.parse(value).toString() == value }.getOrDefault(false)
        fun amount(value: Long?) = value == null || value in 0..999999999999L
        fun title(value: String) = value.isNotBlank() && value.length <= 120
        val ids = entries.map { it.id }.toSet()
        val all = entries.map { it.id } + tasks.map { it.id }
        return make.length <= 40 && model.length <= 60 && plate.length <= 20 && vin.length <= 17 &&
            engine.length <= 80 && body.length <= 24 && (year == null || year in 1886..2100) &&
            (paint == null || paint in 0..0xffffff) && title(name) && info.length <= 3000 && km in 0..99999999 &&
            entries.size <= 2000 && tasks.size <= 500 && all.distinct().size == all.size &&
            (all + id).all { it.matches(Regex("[a-zA-Z0-9-]{1,64}")) } &&
            entries.all { it.extraPhotos in 0..3 && (it.photo || it.extraPhotos == 0) &&
                (it.completedTask == null || it.completedTask.length <= 64) && title(it.title) && date(it.date) && amount(it.cost) && it.details.length <= 3000 &&
                (it.km == null || it.km in 0..km) && (it.source == null || it.source in ids) } &&
            tasks.all { title(it.title) && amount(it.estimate) && (it.due == null || date(it.due)) &&
                (it.everyKm == null || it.everyKm in 1..999999) &&
                (it.everyMonths == null || it.everyMonths in 1..120) &&
                (it.atKm == null || it.atKm in 0..99999999) && (it.source == null || it.source in ids) &&
                (it.assigned == null || sees(it.assigned)) }
    }
}

@Serializable data class Garage(val cars: List<Car>)
@Serializable data class GarageWrite(val car: Car, val jpeg: String? = null,
    val extras: List<String> = emptyList(), val coverJpeg: String? = null, val removeCover: Boolean = false,
    val extended: Boolean = false)
@Serializable data class GarageFile(val data: String)

fun rubles(value: Long) = "${value / 100},${(value % 100).toString().padStart(2, '0')} ₽"

fun parseKopecks(text: String): Long? {
    val clean = text.trim().replace(',', '.')
    if (!Regex("[0-9]{1,10}(\\.[0-9]{1,2})?").matches(clean)) return null
    return clean.substringBefore('.').toLong() * 100 + clean.substringAfter('.', "").padEnd(2, '0').toLong()
}
