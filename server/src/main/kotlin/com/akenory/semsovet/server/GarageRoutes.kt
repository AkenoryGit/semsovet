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

private fun denied(): Nothing = throw Errors.forbidden("Нет доступа к автомобилю")

fun Route.garage(s: Services) {
    get("/garage/{id}/pdf") {
        val me = call.device(s).personId
        val id = call.parameters["id"]!!
        val car = s.database.tx { c ->
            c.car(c.activeFamily(me), id)?.takeIf { it.sees(me) } ?: denied()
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
            Garage(c.query("SELECT payload FROM garage_car WHERE family_id=? ORDER BY id", family) {
                WireJson.decodeFromString(Car.serializer(), it.getString(1))
            }.filter { it.sees(me) })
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
            if (c.car(family, id)?.sees(me) != true) denied()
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
    val people = query("SELECT id FROM person WHERE family_id=? AND left_at IS NULL", family) { it.getString(1) }.toSet()
    if (!(next.editors + next.readers + next.tasks.mapNotNull { it.assigned }).all { it in people }) denied()
    if (!next.valid()) throw Errors.badRequest("Проверьте даты, пробег, суммы и исполнителя")
    val history = old?.entries.orEmpty()
    if (next.entries.take(history.size) != history || next.entries.size > history.size + 1)
        throw Errors.badRequest("Добавляйте по одной записи без изменения истории")
    val entry = next.entries.getOrNull(history.size)
    if ((entry?.photo == true) != (write.jpeg != null)) throw Errors.badRequest("Проверьте фотографию")
    val saved = next.copy(version = next.version + 1,
        entries = if (entry == null) history else history + entry.copy(author = me))
    val json = WireJson.encodeToString(Car.serializer(), saved)
    if (json.toByteArray().size > 512 * 1024) throw Errors.limit("Книга обслуживания заполнена")
    update("""INSERT INTO garage_car(family_id,id,payload) VALUES(?,?,?)
        ON CONFLICT(family_id,id) DO UPDATE SET payload=EXCLUDED.payload""", family, next.id, json)
    if (write.jpeg != null) {
        val bytes = runCatching { Base64.getDecoder().decode(write.jpeg) }.getOrNull()
        if (bytes == null || bytes.size !in 4..4_194_304 || bytes[0] != (-1).toByte() || bytes[1] != (-40).toByte())
            throw Errors.badRequest("Нужен снимок JPEG до 4 МБ")
        val used = queryOne("SELECT coalesce(sum(octet_length(jpeg)),0) FROM garage_photo WHERE family_id=?", family) { it.getLong(1) }!!
        if (used + bytes.size > 256L * 1024 * 1024) throw Errors.limit("В гараже уже 256 МБ фотографий")
        update("INSERT INTO garage_photo VALUES(?,?,?,?)", family, next.id, entry!!.id, bytes)
    }
    return saved
}
