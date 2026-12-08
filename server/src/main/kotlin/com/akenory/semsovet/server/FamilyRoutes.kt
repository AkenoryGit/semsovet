package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.CreateShopListRequest
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteLoginRequest
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LeaveRequest
import com.akenory.semsovet.core.wire.MemberChange
import com.akenory.semsovet.core.wire.OwnerRequest
import com.akenory.semsovet.core.wire.ProfileRequest
import com.akenory.semsovet.core.wire.QrLoginRequest
import com.akenory.semsovet.core.wire.RenameFamilyRequest
import com.akenory.semsovet.core.wire.ShopListMembers
import io.ktor.server.application.ApplicationCall
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.patch
import io.ktor.server.routing.post
import java.sql.Connection

/**
 * Семья (шаг 1.8, 01-family п. 1.2–1.3 и 1.6; адреса и ошибки — server/README.md). Всё, что меняет семью,
 * отвечает её новым состоянием `FamilyState` — телефон просто заменяет своё.
 */
fun Route.family(s: Services) {
    val families = s.families

    get("/family") {
        val device = call.device(s)
        call.respond(s.database.tx { families.state(it, device.personId) })
    }

    post("/family") {
        val device = call.device(s)
        val request = call.receive<CreateFamilyRequest>()
        call.respond(s.database.tx { families.create(it, device.personId, request) })
    }

    patch("/family") {
        val device = call.device(s)
        val request = call.receive<RenameFamilyRequest>()
        call.respond(s.changing(device.personId) { families.rename(it, device.personId, request.familyName) })
    }

    delete("/family") {
        val device = call.device(s)
        call.respond(s.changing(device.personId) { families.delete(it, device.personId) })
    }

    // Списки покупок (шаг 3.1): состав списка решает, кому уходит его область, — как и состав семьи.
    post("/family/shop-lists") {
        val device = call.device(s)
        val request = call.receive<CreateShopListRequest>()
        call.respond(s.changing(device.personId) { families.createShopList(it, device.personId, request) })
    }

    patch("/family/shop-lists/{id}") {
        val device = call.device(s)
        val request = call.receive<ShopListMembers>()
        val id = call.shopListParam()
        call.respond(s.changing(device.personId) { families.shopListMembers(it, device.personId, id, request.members) })
    }

    delete("/family/shop-lists/{id}") {
        val device = call.device(s)
        val id = call.shopListParam()
        call.respond(s.changing(device.personId) { families.deleteShopList(it, device.personId, id) })
    }

    post("/family/invites") {
        val device = call.device(s)
        val request = call.receive<InviteRequest>()
        call.respond(s.database.tx { families.invite(it, device.personId, request) })
    }

    delete("/family/invites/{id}") {
        val device = call.device(s)
        val id = call.parameters["id"]?.toLongOrNull() ?: throw Errors.inviteNotFound()
        call.respond(s.database.tx { families.cancelInvite(it, device.personId, id) })
    }

    post("/family/join") {
        val device = call.device(s)
        val request = call.receive<JoinRequest>()
        call.respond(s.changing(device.personId) { families.join(it, device.personId, request) })
    }

    post("/family/profiles") {
        val device = call.device(s)
        val request = call.receive<ProfileRequest>()
        call.respond(s.changing(device.personId) { families.addProfile(it, device.personId, request) })
    }

    patch("/family/members/{id}") {
        val device = call.device(s)
        val target = call.memberParam()
        val request = call.receive<MemberChange>()
        call.respond(s.changing(device.personId) { families.change(it, device.personId, target, request) })
    }

    // ?forget=true — стереть и желания человека; уже вышедшего — стирает всегда.
    delete("/family/members/{id}") {
        val device = call.device(s)
        val target = call.memberParam()
        val forget = call.request.queryParameters["forget"] == "true"
        call.respond(s.changing(device.personId) { families.remove(it, device.personId, target, forget) })
    }

    post("/family/members/{id}/login") {
        val device = call.device(s)
        val target = call.memberParam()
        call.respond(s.database.tx { families.childLoginCode(it, device.personId, target) })
    }

    post("/family/leave") {
        val device = call.device(s)
        val request = call.receive<LeaveRequest>()
        call.respond(s.changing(device.personId) { families.leave(it, device.personId, request.forget) })
    }

    post("/family/owner") {
        val device = call.device(s)
        val request = call.receive<OwnerRequest>()
        call.respond(s.changing(device.personId) { families.transfer(it, device.personId, request.personId) })
    }

    // Что за приглашение — до входа и до ответа: «Аня зовёт вас в «Семью Ивановых»».
    get("/invites/{code}") {
        call.client(s.minVersions)
        val code = call.parameters["code"].orEmpty().trim().lowercase()
        call.respond(s.database.tx { families.preview(it, code) } ?: throw Errors.inviteNotFound())
    }

    // Вход без почты: по QR-коду, который показал взрослый, и по приглашению ребёнка.
    post("/auth/qr") {
        val client = call.client(s.minVersions)
        val request = call.receive<QrLoginRequest>()
        call.respond(s.database.tx { families.qrLogin(it, request, client) })
    }

    post("/auth/invite") {
        val client = call.client(s.minVersions)
        val request = call.receive<InviteLoginRequest>()
        call.respond(s.database.tx { families.joinAsChild(it, request, client) })
    }

    // Удалить аккаунт через 7 дней и отменить удаление (п. 1.6; обязательно для App Store).
    delete("/auth/account") {
        val device = call.device(s)
        call.respond(s.database.tx { families.deleteAccount(it, device.personId) })
    }

    post("/auth/account/restore") {
        val device = call.device(s)
        call.respond(s.database.tx { families.restoreAccount(it, device.personId) })
    }
}

private fun ApplicationCall.shopListParam(): String =
    parameters["id"]?.takeIf { it.isNotBlank() && it.length <= 64 } ?: throw Errors.shopListNotFound()

private fun ApplicationCall.memberParam(): String =
    parameters["id"]?.takeIf { it.isNotBlank() && it.length <= 64 } ?: throw Errors.memberNotFound()

/**
 * Изменение семьи: состав и роли решают, кто какие области видит, поэтому открытым приложениям семьи —
 * «есть новое» (шаг 1.9). И прежней семье человека, и новой: вышедший или удалённый так узнаёт, что пора стереть.
 */
private suspend fun Services.changing(personId: String, block: (Connection) -> FamilyState): FamilyState {
    val (state, touched) = database.tx { c ->
        val before = families.familyOf(c, personId)
        val state = block(c)
        state to setOfNotNull(before, state.family?.id)
    }
    touched.forEach { live.notify(it) }
    return state
}
