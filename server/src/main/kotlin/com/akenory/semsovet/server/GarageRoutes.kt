package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.*
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.*
import java.sql.Connection
import java.util.Base64

private fun Connection.activeFamily(person: String): String =
    queryOne("SELECT family_id FROM person WHERE id=? AND left_at IS NULL FOR SHARE", person) {
        it.getString(1)
    } ?: throw Errors.noFamily()

private fun Connection.car(family: String, id: String): Car? =
    queryOne("SELECT payload FROM garage_car WHERE family_id=? AND id=?", family, id) {
        WireJson.decodeFromString(Car.serializer(), it.getString(1))
    }

private fun Connection.activePeople(family: String): Set<String> =
    query("SELECT id FROM person WHERE family_id=? AND left_at IS NULL", family) { it.getString(1) }.toSet()

// Машину ушедшего владельца никому не передаём автоматически.
private fun Connection.visibleCar(me: String, id: String): Car {
    val family = activeFamily(me)
    return car(family, id)?.takeIf { it.sees(me) && it.owner in activePeople(family) } ?: denied()
}

private fun denied(): Nothing = throw Errors.forbidden("Нет доступа к автомобилю")

fun Route.garage(s: Services) {
    get("/garage/{id}/pdf") {
        val me = call.device(s).personId
        val id = call.parameters["id"]!!
        val car = s.database.tx { c ->
            c.visibleCar(me, id)
        }
        val query = call.request.queryParameters
        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            car.serviceBook(query["costs"] == "true", query["notes"] == "true")
        }
        call.respond(GarageFile(Base64.getEncoder().encodeToString(result)))
    }

    get("/garage") {
        val me = call.device(s).personId
        call.respond(s.database.tx { c ->
            val family = c.activeFamily(me)
            val active = c.activePeople(family)
            Garage(c.query("SELECT payload FROM garage_car WHERE family_id=? ORDER BY id", family) {
                WireJson.decodeFromString(Car.serializer(), it.getString(1))
            }.filter { it.owner in active && it.sees(me) })
        })
    }

    post("/garage") {
        val me = call.device(s).personId
        val write = call.receive<GarageWrite>()
        call.respond(s.database.tx { it.saveCar(me, write) })
    }

    get("/garage/{id}/photo/{entry}") {
        val me = call.device(s).personId
        val id = call.parameters["id"]!!
        val entry = call.parameters["entry"]!!
        call.respond(s.database.tx { c ->
            val family = c.activeFamily(me)
            c.visibleCar(me, id)
            c.queryOne("SELECT jpeg FROM garage_photo WHERE family_id=? AND car_id=? AND entry_id=?", family, id, entry) {
                GarageFile(Base64.getEncoder().encodeToString(it.getBytes(1)))
            } ?: throw Errors.fileNotFound()
        })
    }
}

private fun Connection.saveCar(me: String, write: GarageWrite): Car {
    val family = activeFamily(me)
    // Сериализуем также создание и проверку лимитов, в том числе для двух телефонов.
    queryOne("SELECT id FROM family WHERE id=? FOR UPDATE", family) { it.getString(1) }
    val next = write.car
    val old = car(family, next.id)
    if (old == null) {
        if (next.owner != me) denied()
        if (queryOne("SELECT count(*) FROM garage_car WHERE family_id=?", family) { it.getInt(1) }!! >= 30)
            throw Errors.limit("В гараже уже 30 машин")
    } else {
        if (!old.edits(me) || old.owner != next.owner || (old.owner != me && !old.sameAccess(next))) denied()
    }
    if ((old?.version ?: 0L) != next.version) throw Errors.limit("Данные изменились. Обновите гараж")
    // Старое приложение не возвращает новые поля и данные о дополнительных снимках.
    if (!write.extended && old != null && (old.make.isNotEmpty() || old.model.isNotEmpty() ||
            old.year != null || old.vin.isNotEmpty() || old.plate.isNotEmpty() || old.engine.isNotEmpty() ||
            old.body.isNotEmpty() || old.paint != null) &&
        next.copy(make = old.make, model = old.model, year = old.year, vin = old.vin, plate = old.plate,
            engine = old.engine, body = old.body, paint = old.paint) != next)
        throw Errors.limit("Обновите приложение для изменения карточки")
    val people = activePeople(family)
    if (next.owner !in people) denied()
    if (!((next.editors + next.readers) - (old?.editors.orEmpty() + old?.readers.orEmpty())).all { it in people }) denied()
    val prior = old?.tasks.orEmpty().associateBy { it.id }
    if (next.tasks.any { it.assigned != null && it.assigned !in people && it.assigned != prior[it.id]?.assigned }) denied()
    if (!next.valid()) throw Errors.badRequest("Проверьте даты, пробег, суммы и исполнителя")
    val history = old?.entries.orEmpty()
    if (next.entries.take(history.size) != history || next.entries.size > history.size + 1)
        throw Errors.badRequest("Добавляйте по одной записи без изменения истории")
    val entry = next.entries.getOrNull(history.size)
    if ((entry?.photo == true) != (write.jpeg != null)) throw Errors.badRequest("Проверьте фотографию")
    if (write.extras.size != (entry?.extraPhotos ?: 0) ||
        (write.coverJpeg != null && write.removeCover)) throw Errors.badRequest("Проверьте снимки")
    if (entry?.completedTask != null && (entry.completedTask !in prior || next.tasks.any { it.id == entry.completedTask }))
        throw Errors.badRequest("Проверьте выполненное дело")
    val saved = next.copy(cover = write.coverJpeg != null || (!write.removeCover && old?.cover == true),
        version = next.version + 1,
        readers = next.readers.intersect(people),
        editors = next.editors.intersect(people),
        tasks = next.tasks.map { task -> task.copy(assigned = task.assigned?.takeIf { it in people }) },
        entries = if (entry == null) history else history + entry.copy(author = me))
    val json = WireJson.encodeToString(Car.serializer(), saved)
    if (json.toByteArray().size > 512 * 1024) throw Errors.limit("Книга обслуживания заполнена")
    update("""INSERT INTO garage_car(family_id,id,payload) VALUES(?,?,?)
        ON CONFLICT(family_id,id) DO UPDATE SET payload=EXCLUDED.payload""", family, next.id, json)
    // Подчёркивание запрещено в идентификаторах записей. Служебные ключи не пересекаются со старыми.
    if (write.coverJpeg != null || write.removeCover)
        update("DELETE FROM garage_photo WHERE family_id=? AND car_id=? AND entry_id=?", family, next.id, "_cover")
    val images = buildMap {
        write.coverJpeg?.let { put("_cover", it) }
        write.jpeg?.let { put(entry!!.id, it) }
        write.extras.forEachIndexed { index, image -> put(entry!!.id + "_" + index, image) }
    }
    for ((key, image) in images) {
        val bytes = runCatching { Base64.getDecoder().decode(image) }.getOrNull()
        if (bytes == null || bytes.size !in 4..4_194_304 || !validJpeg(bytes))
            throw Errors.badRequest("Нужен снимок JPEG до 4 МБ")
        val used = queryOne("SELECT coalesce(sum(octet_length(jpeg)),0) FROM garage_photo WHERE family_id=?", family) { it.getLong(1) }!!
        if (used + bytes.size > 256L * 1024 * 1024) throw Errors.limit("В гараже уже 256 МБ фотографий")
        update("INSERT INTO garage_photo VALUES(?,?,?,?)", family, next.id, key, bytes)
    }
    return saved
}

// Проверяем размер до декодирования на телефоне. Клиент сжимает снимки до 1600 px.
private fun validJpeg(bytes: ByteArray): Boolean = runCatching {
    javax.imageio.stream.MemoryCacheImageInputStream(bytes.inputStream()).use { input ->
        val reader = javax.imageio.ImageIO.getImageReadersByFormatName("JPEG").next()
        try {
            reader.input = input
            reader.getWidth(0) in 1..1600 && reader.getHeight(0) in 1..1600
        } finally {
            reader.dispose()
        }
    }
}.getOrDefault(false)
