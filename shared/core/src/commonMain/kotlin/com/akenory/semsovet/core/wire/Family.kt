package com.akenory.semsovet.core.wire

import com.akenory.semsovet.core.family.Role
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------- семья (шаг 1.8, 01-family п. 1.2–1.3, 1.6)
// Время — миллисекунды от 1970 года (UTC). Адреса и ошибки — server/README.md.

/**
 * Состав семьи глазами человека: кто он ([account]), его семья ([family], null — семьи нет, телефон показывает
 * «Новая семья») и [notice] — почему семьи больше нет («Семью «…» удалил владелец»), пока человек не создал
 * новую или не вошёл в другую. Ответ на `GET /family` и на всё, что меняет семью.
 */
@Serializable
data class FamilyState(val account: Account, val family: FamilyInfo? = null, val notice: String? = null)

/**
 * Семья: [ownerId] — владелец, [version] растёт с каждым изменением состава (по нему телефон узнает, что пора
 * перечитать семью, — шаг 1.9). Люди — по порядку вступления; [invites] — приглашения, которые ждут ответа,
 * видны только взрослым.
 */
@Serializable
data class FamilyInfo(
    val id: String,
    val name: String,
    val ownerId: String,
    val version: Long,
    val members: List<MemberInfo>,
    val invites: List<PendingInvite> = emptyList(),
    val shopLists: List<ShopListInfo> = emptyList(),
)

/**
 * Список покупок, который виден этому человеку (03-shopping п. 3.1): [members] — кто его видит, по порядку семьи;
 * [everyone] — «вся семья без родственников», новые люди семьи увидят его сами. «Продукты» есть всегда.
 * Название и значок — запись `shop_list` в области списка, их возит обмен.
 */
@Serializable
data class ShopListInfo(val id: String, val members: List<String>, val everyone: Boolean)

/** `POST /family/shop-lists`: новый список; [id] придумывает телефон, [members] = null — вся семья без родственников. */
@Serializable
data class CreateShopListRequest(val id: String, val members: List<String>? = null)

/** `PATCH /family/shop-lists/{id}`: кто видит список; [members] = null — вся семья без родственников. */
@Serializable
data class ShopListMembers(val members: List<String>? = null)

/**
 * Человек семьи. [hasApp] = false — профиль без телефона, его ведут взрослые. [left] — вышел или его удалили:
 * его желания остаются у семьи с пометкой «вышел». [deleteAt] — аккаунт удалится в это время (п. 1.6).
 */
@Serializable
data class MemberInfo(
    val id: String,
    val name: String,
    val role: Role,
    val hasApp: Boolean,
    val joinedAt: Long,
    val left: Boolean = false,
    val deleteAt: Long? = null,
)

/** Приглашение, которое ждёт ответа: [personId] — на место профиля без телефона («отдать» профиль). */
@Serializable
data class PendingInvite(
    val id: Long,
    val role: Role,
    val createdBy: String,
    val expiresAt: Long,
    val personId: String? = null,
)

/** `POST /family`: новая семья, её создатель — взрослый и владелец. */
@Serializable
data class CreateFamilyRequest(val familyName: String, val name: String)

/** `PATCH /family`: новое название. */
@Serializable
data class RenameFamilyRequest(val familyName: String)

/** `POST /family/invites`: пригласить с ролью [role] или на место профиля [personId] (тогда роль — его). */
@Serializable
data class InviteRequest(val role: Role, val personId: String? = null)

/** Приглашение готово: [link] — для «Поделиться» и QR-кода; показывается один раз, на сервере только его SHA-256. */
@Serializable
data class InviteCreated(val link: String, val role: Role, val expiresAt: Long, val state: FamilyState)

/**
 * `GET /invites/{code}`: что за приглашение, до входа и до ответа. Приглашение ребёнка ([role] = CHILD)
 * принимается и без почты — `POST /auth/invite`. [personName] — имя профиля, который отдают.
 */
@Serializable
data class InvitePreview(val familyName: String, val invitedBy: String, val role: Role, val personName: String? = null)

/** `POST /family/join`: принять приглашение; [name] — как зовут, если ещё не назвались. */
@Serializable
data class JoinRequest(val code: String, val name: String = "")

/** `POST /auth/invite`: принять приглашение ребёнка без почты и войти на этом телефоне. */
@Serializable
data class InviteLoginRequest(val code: String, val deviceName: String, val name: String = "")

/** `POST /auth/qr`: войти по QR-коду, который показал взрослый («Войти на его телефоне»). */
@Serializable
data class QrLoginRequest(val code: String, val deviceName: String)

/** `POST /family/profiles`: добавить человека без приложения. */
@Serializable
data class ProfileRequest(val name: String, val role: Role)

/** `PATCH /family/members/{id}`: что поменять; null — оставить как есть. */
@Serializable
data class MemberChange(val name: String? = null, val role: Role? = null)

/** `POST /family/leave`: выйти; [forget] — стереть и свои желания. */
@Serializable
data class LeaveRequest(val forget: Boolean = false)

/** `POST /family/owner`: передать семью другому взрослому. */
@Serializable
data class OwnerRequest(val personId: String)

/** QR-код входа без почты: [link] — в QR-код, действует до [expiresAt], один раз. */
@Serializable
data class ChildLoginCode(val link: String, val expiresAt: Long)
