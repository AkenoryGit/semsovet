package com.akenory.semsovet.data.net

import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateFamilyRequest
import com.akenory.semsovet.core.wire.CreateShopListRequest
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyInfo
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InviteLoginRequest
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.InviteRequest
import com.akenory.semsovet.core.wire.JoinRequest
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.MemberChange
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.core.wire.OwnerRequest
import com.akenory.semsovet.core.wire.PendingInvite
import com.akenory.semsovet.core.wire.ProfileRequest
import com.akenory.semsovet.core.wire.QrLoginRequest
import com.akenory.semsovet.core.wire.RenameFamilyRequest
import com.akenory.semsovet.core.wire.ShopListInfo
import com.akenory.semsovet.core.wire.ShopListMembers
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import com.akenory.semsovet.core.family.Person as Actor

// Семья в сервере в памяти (шаг 1.8а) — те же адреса, ответы и правила, что `server/.../Families.kt`
// и `FamilyRoutes.kt` (server/README.md → «Семья»), упрощённо: для тестов слоя данных и экранов.

class FakeFamily(val id: String, var name: String, var ownerId: String, var version: Long = 1) {
    /** Списки покупок (шаг 3.1): id → кого выбрали, null — вся семья без родственников. «Продукты» — всегда. */
    val shopLists = linkedMapOf<String, Set<String>?>(ShopLists.PRODUCTS to null)
}

/** Приглашение или QR-код входа без почты ([login]); [personId] — на место профиля. */
class FakeInvite(
    val id: Long,
    val code: String,
    val familyId: String,
    val role: Role,
    val createdBy: String,
    val expiresAt: Long,
    val personId: String? = null,
    val login: Boolean = false,
)

private const val DAY = 86_400_000L

/** Адреса без входа: что за приглашение, вход по приглашению ребёнка и по QR-коду. */
internal fun FakeServer.openFamily(scope: MockRequestHandleScope, request: HttpRequestData, path: String, client: ClientInfo): HttpResponseData? = with(scope) {
    val m = request.method
    when {
        m == HttpMethod.Get && path.startsWith("/invites/") -> {
            val invite = liveInvite(path.removePrefix("/invites/"), login = false) ?: return gone(scope)
            val family = families.first { it.id == invite.familyId }
            val by = byId(invite.createdBy)?.name.orEmpty()
            ok(InvitePreview.serializer(), InvitePreview(family.name, by, invite.role, invite.personId?.let { byId(it)?.name }))
        }
        m == HttpMethod.Post && path == "/auth/invite" -> {
            val body = body(request, InviteLoginRequest.serializer())
            val invite = liveInvite(body.code, login = false) ?: return gone(scope)
            if (invite.role != Role.CHILD) {
                return error(HttpStatusCode.Forbidden, ErrorCodes.EMAIL_NEEDED, "Это приглашение принимают после входа по почте")
            }
            invites.remove(invite)
            val person = invite.personId?.let { byId(it) }?.also { it.hasApp = true }
                ?: FakeServer.Person(newPersonId(), null, body.name, invite.familyId, Role.CHILD, joinedAt = now).also { others += it }
            bump(invite.familyId)
            ok(LoginResponse.serializer(), login(person, body.deviceName, client))
        }
        m == HttpMethod.Post && path == "/auth/qr" -> {
            val body = body(request, QrLoginRequest.serializer())
            val invite = liveInvite(body.code, login = true) ?: return gone(scope)
            invites.remove(invite)
            val person = byId(invite.personId!!)!!.also { it.hasApp = true }
            ok(LoginResponse.serializer(), login(person, body.deviceName, client))
        }
        else -> null
    }
}

/** Адреса семьи вошедшего [device]. Чужой адрес — null. */
internal fun FakeServer.family(scope: MockRequestHandleScope, request: HttpRequestData, path: String, device: FakeServer.Device): HttpResponseData? = with(scope) {
    val me = device.person
    val m = request.method
    val family = me.familyId?.let { id -> families.firstOrNull { it.id == id } }
    fun state(person: FakeServer.Person = me) = ok(FamilyState.serializer(), stateOf(person))
    fun deny(text: String?) = text?.let { error(HttpStatusCode.Forbidden, ErrorCodes.FORBIDDEN, it) }
    val noFamily = { error(HttpStatusCode.NotFound, ErrorCodes.NO_FAMILY, "Вы не в семье") }
    val noMember = { error(HttpStatusCode.NotFound, ErrorCodes.MEMBER_NOT_FOUND, "Этого человека нет в семье") }
    val noList = { error(HttpStatusCode.NotFound, ErrorCodes.SHOP_LIST_NOT_FOUND, "Этого списка уже нет") }
    fun people() = everyone().filter { family != null && it.familyId == family.id }.map(::actor)
    fun member(id: String) = byId(id)?.takeIf { family != null && it.familyId == family.id }
    when {
        m == HttpMethod.Get && path == "/family" -> state()
        m == HttpMethod.Post && path == "/family" -> {
            if (family != null) return error(HttpStatusCode.Conflict, ErrorCodes.ALREADY_IN_FAMILY, "Вы уже в семье")
            val body = body(request, CreateFamilyRequest.serializer())
            val created = FakeFamily("f${next++}", body.familyName, me.id).also { families += it }
            me.familyId = created.id
            me.name = body.name
            me.role = Role.ADULT
            me.joinedAt = now
            me.notice = null
            state()
        }
        path == "/family" || path.startsWith("/family/") -> {
            if (m == HttpMethod.Post && path == "/family/join") return join(scope, request, me, family)
            val f = family ?: return noFamily()
            val actor = actor(me)
            when {
                m == HttpMethod.Patch && path == "/family" -> {
                    deny(FamilyRules.renameFamily(actor))?.let { return it }
                    f.name = body(request, RenameFamilyRequest.serializer()).familyName
                    f.version++
                    state()
                }
                m == HttpMethod.Delete && path == "/family" -> {
                    deny(FamilyRules.deleteFamily(actor, f.ownerId))?.let { return it }
                    val members = everyone().filter { it.familyId == f.id }
                    members.forEach { person ->
                        person.familyId = null
                        if (person != me) person.notice = "Семью «${f.name}» удалил владелец"
                    }
                    others.removeAll { it in members && (!it.hasApp || it.left) }
                    invites.removeAll { it.familyId == f.id }
                    families.remove(f)
                    state()
                }
                m == HttpMethod.Post && path == "/family/invites" -> {
                    val body = body(request, InviteRequest.serializer())
                    val profile = body.personId?.let { member(it) ?: return noMember() }
                    deny(if (profile != null) FamilyRules.handOver(actor, actor(profile)) else FamilyRules.invite(actor))?.let { return it }
                    val code = newCode()
                    val invite = FakeInvite(next++, code, f.id, profile?.role ?: body.role, me.id, now + FamilyRules.INVITE_DAYS * DAY, profile?.id)
                    invites += invite
                    ok(InviteCreated.serializer(), InviteCreated(Links.invite(code), invite.role, invite.expiresAt, stateOf(me)))
                }
                m == HttpMethod.Delete && path.startsWith("/family/invites/") -> {
                    val id = path.removePrefix("/family/invites/").toLongOrNull()
                    if (!invites.removeAll { it.id == id && it.familyId == f.id && !it.login }) return gone(scope)
                    state()
                }
                m == HttpMethod.Post && path == "/family/shop-lists" -> {
                    val body = body(request, CreateShopListRequest.serializer())
                    if (body.id !in f.shopLists) {
                        deny(ShopLists.create(actor, f.shopLists.size - 1))?.let { return it }
                        val chosen = body.members?.toSet()
                        deny(ShopLists.changeMembers(actor, people(), setOf(me.id), chosen))?.let { return it }
                        f.shopLists[body.id] = chosen
                        f.version++
                    }
                    state()
                }
                m == HttpMethod.Patch && path.startsWith("/family/shop-lists/") -> {
                    val id = path.removePrefix("/family/shop-lists/")
                    if (id !in f.shopLists) return noList()
                    val chosen = body(request, ShopListMembers.serializer()).members?.toSet()
                    deny(ShopLists.changeMembers(actor, people(), ShopLists.members(people(), f.shopLists[id]), chosen))?.let { return it }
                    f.shopLists[id] = chosen
                    f.version++
                    state()
                }
                m == HttpMethod.Delete && path.startsWith("/family/shop-lists/") -> {
                    val id = path.removePrefix("/family/shop-lists/")
                    if (id !in f.shopLists) return noList()
                    deny(ShopLists.delete(actor, id, ShopLists.members(people(), f.shopLists[id])))?.let { return it }
                    f.shopLists.remove(id)
                    f.version++
                    state()
                }
                m == HttpMethod.Post && path == "/family/profiles" -> {
                    deny(FamilyRules.invite(actor))?.let { return it }
                    val body = body(request, ProfileRequest.serializer())
                    others += FakeServer.Person(newPersonId(), null, body.name, f.id, body.role, hasApp = false, joinedAt = now)
                    f.version++
                    state()
                }
                m == HttpMethod.Post && path.startsWith("/family/members/") && path.endsWith("/login") -> {
                    val target = member(path.removePrefix("/family/members/").removeSuffix("/login")) ?: return noMember()
                    deny(FamilyRules.childLogin(actor, actor(target), target.email != null))?.let { return it }
                    invites.removeAll { it.login && it.personId == target.id }
                    val code = newCode()
                    val expires = now + FamilyRules.CHILD_LOGIN_MINUTES * 60_000L
                    invites += FakeInvite(next++, code, f.id, target.role, me.id, expires, target.id, login = true)
                    ok(ChildLoginCode.serializer(), ChildLoginCode(Links.childLogin(code), expires))
                }
                m == HttpMethod.Patch && path.startsWith("/family/members/") -> {
                    val target = member(path.removePrefix("/family/members/")) ?: return noMember()
                    val body = body(request, MemberChange.serializer())
                    body.role?.let { role ->
                        deny(FamilyRules.changeRole(actor, actor(target), role, f.ownerId))?.let { return it }
                        target.role = role
                    }
                    body.name?.let { name ->
                        deny(FamilyRules.rename(actor, actor(target)))?.let { return it }
                        target.name = name
                    }
                    f.version++
                    state()
                }
                m == HttpMethod.Delete && path.startsWith("/family/members/") -> {
                    val target = member(path.removePrefix("/family/members/")) ?: return noMember()
                    deny(FamilyRules.remove(actor, actor(target), f.ownerId))?.let { return it }
                    val forget = request.url.parameters["forget"] == "true"
                    if (forget || target.left) {
                        if (!target.left) leaveFamily(target, "Вас удалили из семьи «${f.name}»")
                        others.remove(target)
                    } else {
                        leaveFamily(target, "Вас удалили из семьи «${f.name}»")
                    }
                    f.version++
                    state()
                }
                m == HttpMethod.Post && path == "/family/leave" -> {
                    deny(FamilyRules.leave(actor, f.ownerId))?.let { return it }
                    val moved = leaveFamily(me, null)
                    f.version++
                    state(moved)
                }
                m == HttpMethod.Post && path == "/family/owner" -> {
                    val target = member(body(request, OwnerRequest.serializer()).personId) ?: return noMember()
                    deny(FamilyRules.transferOwner(actor, actor(target), f.ownerId))?.let { return it }
                    f.ownerId = target.id
                    f.version++
                    state()
                }
                else -> null
            }
        }
        m == HttpMethod.Delete && path == "/auth/account" -> {
            if (me.deleteAt == null) me.deleteAt = now + FamilyRules.DELETE_ACCOUNT_DAYS * DAY
            state()
        }
        m == HttpMethod.Post && path == "/auth/account/restore" -> {
            me.deleteAt = null
            state()
        }
        else -> null
    }
}

/** `POST /family/join`: на место профиля — человек становится им, его почта и телефоны переезжают. */
private fun FakeServer.join(scope: MockRequestHandleScope, request: HttpRequestData, me: FakeServer.Person, family: FakeFamily?): HttpResponseData = with(scope) {
    if (family != null) return error(HttpStatusCode.Conflict, ErrorCodes.ALREADY_IN_FAMILY, "Вы уже в семье")
    val body = body(request, JoinRequest.serializer())
    val invite = liveInvite(body.code, login = false) ?: return gone(scope)
    invites.remove(invite)
    bump(invite.familyId)
    val profile = invite.personId?.let { byId(it) }
    val person = if (profile != null) {
        others.remove(profile)
        val merged = FakeServer.Person(profile.id, me.email, profile.name, profile.familyId, profile.role, joinedAt = profile.joinedAt)
        me.email?.let { people[it] = merged } ?: run { others.remove(me); others += merged }
        devices.filter { it.person == me }.forEach { it.person = merged }
        merged
    } else {
        me.familyId = invite.familyId
        me.role = invite.role
        me.joinedAt = now
        me.notice = null
        if (body.name.isNotBlank()) me.name = body.name
        me
    }
    ok(FamilyState.serializer(), stateOf(person))
}

/**
 * Человек уходит из семьи: строка остаётся семье «вышел», а почта и телефоны переезжают в новую строку без
 * семьи — у него новый `personId`. Профиль без телефона просто помечается. Возвращает того, кто ушёл.
 */
private fun FakeServer.leaveFamily(target: FakeServer.Person, notice: String?): FakeServer.Person {
    target.left = true
    if (!target.hasApp) return target
    val moved = FakeServer.Person(newPersonId(), target.email, target.name, notice = notice, deleteAt = target.deleteAt)
    if (target.email != null) people[target.email] = moved else others += moved
    others += target
    devices.filter { it.person == target }.forEach { it.person = moved }
    return moved
}

private fun FakeServer.stateOf(person: FakeServer.Person): FamilyState {
    val family = person.familyId?.let { id -> families.firstOrNull { it.id == id } }
    return FamilyState(account(person), family?.let { info(it, person) }, person.notice.takeIf { family == null })
}

private fun FakeServer.info(family: FakeFamily, viewer: FakeServer.Person): FamilyInfo {
    val members = everyone().filter { it.familyId == family.id }.sortedBy { it.joinedAt }
    val adult = viewer.role == Role.ADULT && !viewer.left
    return FamilyInfo(
        id = family.id,
        name = family.name,
        ownerId = family.ownerId,
        version = family.version,
        members = members.map { MemberInfo(it.id, it.name, it.role, it.hasApp, it.joinedAt, it.left, it.deleteAt) },
        invites = if (!adult) emptyList() else invites.filter { it.familyId == family.id && !it.login }.map {
            PendingInvite(it.id, it.role, it.createdBy, it.expiresAt, it.personId)
        },
        shopLists = family.shopLists.mapNotNull { (id, chosen) ->
            val who = ShopLists.members(members.map(::actor), chosen)
            if (viewer.id in who) ShopListInfo(id, members.map { it.id }.filter { it in who }, everyone = chosen == null) else null
        },
    )
}

private fun FakeServer.liveInvite(code: String, login: Boolean): FakeInvite? =
    invites.firstOrNull { it.code == code && it.login == login && it.expiresAt > now }

private fun FakeServer.byId(id: String): FakeServer.Person? = everyone().firstOrNull { it.id == id }

private fun FakeServer.bump(familyId: String) {
    families.firstOrNull { it.id == familyId }?.let { it.version++ }
}

private fun FakeServer.gone(scope: MockRequestHandleScope): HttpResponseData =
    with(scope) { error(HttpStatusCode.NotFound, ErrorCodes.INVITE_NOT_FOUND, "Приглашение устарело, уже принято или отменено") }

private fun actor(person: FakeServer.Person) = Actor(person.id, person.role, person.hasApp, person.left)

private fun newCode(): String = (1..Links.CODE_LENGTH).map { Links.ALPHABET.random() }.joinToString("")

/** Код последнего приглашения в семью (для тестов: «получили ссылку»). */
fun FakeServer.lastInviteLink(): String = Links.invite(invites.last { !it.login }.code)

/** У [email] уже есть семья [familyName]: он — [name], взрослый и владелец. Для тестов экранов. */
fun FakeServer.familyFor(email: String, familyName: String = "Семья Ивановых", name: String = "Паша"): FakeFamily {
    val owner = people.getOrPut(email) { FakeServer.Person(newPersonId(), email) }
    val family = FakeFamily("f${next++}", familyName, owner.id).also { families += it }
    owner.name = name
    owner.familyId = family.id
    owner.role = Role.ADULT
    owner.joinedAt = now
    return family
}

/**
 * Ещё один человек в семье [family]: с почтой — тот, кто входил (или войдёт) по ней, без почты — профиль без
 * телефона. Вступил позже всех.
 */
fun FakeServer.addMember(family: FakeFamily, name: String, role: Role = Role.ADULT, email: String? = null): FakeServer.Person {
    val person = email?.let { people.getOrPut(it) { FakeServer.Person(newPersonId(), it) } }
        ?: FakeServer.Person(newPersonId(), null, hasApp = false).also { others += it }
    person.name = name
    person.familyId = family.id
    person.role = role
    person.joinedAt = now + next++
    family.version++
    return person
}

/** Приглашение в [family] с ролью [role] от [by]: ссылка, как её отдаёт `POST /family/invites`. */
fun FakeServer.inviteLink(family: FakeFamily, role: Role, by: FakeServer.Person): String {
    val code = newCode()
    invites += FakeInvite(next++, code, family.id, role, by.id, now + FamilyRules.INVITE_DAYS * DAY)
    return Links.invite(code)
}

/** Семья человека с почтой [email], как её хранит телефон после ответа сервера (`Session.FAMILY`). */
fun FakeServer.familyJson(email: String): String =
    com.akenory.semsovet.core.wire.WireJson.encodeToString(FamilyState.serializer(), stateOf(people.getValue(email)))

/** QR-код входа без почты для [person] из [family]: ссылка, как её отдаёт `POST /family/members/{id}/login`. */
fun FakeServer.childLoginLink(family: FakeFamily, person: FakeServer.Person, by: FakeServer.Person): String {
    val code = newCode()
    invites += FakeInvite(next++, code, family.id, person.role, by.id, now + FamilyRules.CHILD_LOGIN_MINUTES * 60_000L, person.id, login = true)
    return Links.childLogin(code)
}
