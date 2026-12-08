package com.akenory.semsovet.server

import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.sync.FamilyAccess
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.CreateShopListRequest
import com.akenory.semsovet.core.wire.CreateFamilyRequest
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
import com.akenory.semsovet.core.wire.PendingInvite
import com.akenory.semsovet.core.wire.ProfileRequest
import com.akenory.semsovet.core.wire.QrLoginRequest
import com.akenory.semsovet.core.wire.ShopListInfo
import java.security.MessageDigest
import java.security.SecureRandom
import java.sql.Connection
import java.sql.ResultSet
import java.time.OffsetDateTime

/**
 * Человек семьи в базе сервера. [hasAccount] — есть почта или вошедший телефон: такому при выходе нужна новая
 * строка без семьи, профилю без телефона — нет.
 */
data class Member(
    val id: String,
    val name: String,
    val email: String?,
    val role: Role,
    val hasApp: Boolean,
    val hasAccount: Boolean,
    val joinedAt: Long,
    val left: Boolean,
    val deleteAt: Long?,
) {
    val person: Person get() = Person(id, role, hasApp, left)

    fun wire() = MemberInfo(id, name, role, hasApp, joinedAt, left, deleteAt)
}

/** Семья, в которой спрашивающий: заблокирована до конца транзакции, люди — по порядку вступления. */
class FamilyContext(val id: String, val name: String, val ownerId: String, val members: List<Member>, val me: Member) {
    fun member(id: String): Member = members.firstOrNull { it.id == id } ?: throw Errors.memberNotFound()
}

/**
 * Семьи (шаг 1.8, 01-family п. 1.2–1.3 и 1.6): создать, состав и роли, приглашения ссылкой и QR-кодом, вход
 * ребёнка по QR, профиль без телефона, выход, удаление из семьи, передача владения, удаление семьи и аккаунта.
 * Кто что может — `FamilyRules` из `shared/core`, те же правила видит телефон. Всё здесь — внутри транзакции
 * вызывающего; изменения состава одной семьи идут по очереди (блокировка строки семьи).
 *
 * Строка `person` — и человек семьи, и аккаунт. Человек уходит из семьи — его строка остаётся ей с пометкой
 * «вышел» (желания живут под тем же id), а почта и телефоны переезжают в новую строку без семьи: так новая семья
 * не увидит старых желаний, а старая — новых.
 */
class Families(private val accounts: Accounts, private val random: SecureRandom = SecureRandom()) {

    // ------------------------------------------------------------ чтение

    /** Состав семьи глазами человека [personId]; семьи нет — `family` = null и, может быть, почему. */
    fun state(c: Connection, personId: String): FamilyState {
        val account = accounts.account(c, personId) ?: throw Errors.unauthorized()
        val (familyId, notice) = c.queryOne("SELECT family_id, notice FROM person WHERE id = ? AND left_at IS NULL", personId) {
            it.getString(1) to it.getString(2)
        } ?: (null to null)
        val family = familyId?.let { info(c, it, personId) }
        return FamilyState(account, family, if (family == null) notice else null)
    }

    private fun info(c: Connection, familyId: String, viewerId: String): FamilyInfo? {
        val (name, owner, version) = c.queryOne("SELECT name, owner_id, version FROM family WHERE id = ?", familyId) {
            Triple(it.getString(1), it.getString(2), it.getLong(3))
        } ?: return null
        val members = members(c, familyId)
        val viewer = members.firstOrNull { it.id == viewerId }
        val invites = if (viewer != null && FamilyRules.invite(viewer.person) == null) pending(c, familyId) else emptyList()
        val order = members.map { it.id }
        val lists = shopRows(c, familyId).mapNotNull { (id, chosen) ->
            val who = ShopLists.members(members.map { it.person }, chosen)
            if (viewerId in who) ShopListInfo(id, order.filter { it in who }, everyone = chosen == null) else null
        }
        return FamilyInfo(familyId, name, owner, version, members.map { it.wire() }, invites, lists)
    }

    /**
     * Списки покупок семьи: id → кого выбрали (null — вся семья без родственников). «Продукты» — первыми и всегда,
     * остальные — по порядку создания.
     */
    private fun shopRows(c: Connection, familyId: String): List<Pair<String, Set<String>?>> {
        val rows = c.query("SELECT id, members FROM shop_list WHERE family_id = ? ORDER BY created_at, id", familyId) {
            it.getString(1) to it.getString(2)?.split(',')?.filter(String::isNotEmpty)?.toSet()
        }
        val products = rows.firstOrNull { it.first == ShopLists.PRODUCTS } ?: (ShopLists.PRODUCTS to null)
        return listOf(products) + rows.filter { it.first != ShopLists.PRODUCTS }
    }

    /** Люди семьи: сначала те, кто в ней, по порядку вступления, затем вышедшие. */
    fun members(c: Connection, familyId: String): List<Member> = c.query(
        """
        SELECT p.id, p.name, p.email, p.role, p.has_app, p.joined_at, p.left_at IS NOT NULL, p.delete_at,
               p.email IS NOT NULL OR EXISTS (SELECT 1 FROM device d WHERE d.person_id = p.id)
        FROM person p WHERE p.family_id = ? ORDER BY p.left_at IS NOT NULL, p.joined_at, p.id
        """.trimIndent(),
        familyId,
    ) { it.member() }

    private fun ResultSet.member() = Member(
        id = getString(1),
        name = getString(2),
        email = getString(3),
        role = Role.of(getString(4)) ?: Role.RELATIVE,
        hasApp = getBoolean(5),
        joinedAt = getObject(6, OffsetDateTime::class.java)?.millis() ?: 0,
        left = getBoolean(7),
        deleteAt = getObject(8, OffsetDateTime::class.java)?.millis(),
        hasAccount = getBoolean(9),
    )

    private fun pending(c: Connection, familyId: String): List<PendingInvite> = c.query(
        "SELECT id, role, created_by, expires_at, person_id FROM invite WHERE family_id = ? AND expires_at > now() ORDER BY id",
        familyId,
    ) { PendingInvite(it.getLong(1), Role.of(it.getString(2)) ?: Role.RELATIVE, it.getString(3), it.getObject(4, OffsetDateTime::class.java).millis(), it.getString(5)) }

    /** Права семьи для обмена (шаг 1.9): кто какие области видит и куда пишет. */
    fun access(c: Connection, familyId: String): FamilyAccess {
        val people = members(c, familyId).map { it.person }
        val lists = shopRows(c, familyId).associate { (id, chosen) -> id to ShopLists.members(people, chosen) }
        return FamilyAccess(people, shopLists = lists)
    }

    /** Версия состава семьи: растёт с каждым изменением людей и ролей — по ней телефон перечитывает `/family`. */
    fun version(c: Connection, familyId: String): Long? =
        c.queryOne("SELECT version FROM family WHERE id = ?", familyId) { it.getLong(1) }

    /** Семья, в которой человек сейчас (не вышедший). */
    fun familyOf(c: Connection, personId: String): String? =
        c.queryOne("SELECT family_id FROM person WHERE id = ? AND left_at IS NULL", personId) { it.getString(1) }

    /** Семья спрашивающего, заблокированная до конца транзакции; не в семье — 404 `no_family`. */
    fun context(c: Connection, personId: String): FamilyContext {
        val familyId = familyOf(c, personId) ?: throw Errors.noFamily()
        val (name, owner) = lockFamily(c, familyId) ?: throw Errors.noFamily()
        val members = members(c, familyId)
        // Пока ждали блокировку, человека могли удалить из семьи.
        val me = members.firstOrNull { it.id == personId && !it.left } ?: throw Errors.noFamily()
        return FamilyContext(familyId, name, owner, members, me)
    }

    private fun lockFamily(c: Connection, familyId: String): Pair<String, String>? =
        c.queryOne("SELECT name, owner_id FROM family WHERE id = ? FOR UPDATE", familyId) { it.getString(1) to it.getString(2) }

    /** Состав поменялся — телефоны перечитают семью (шаг 1.9). */
    private fun touch(c: Connection, familyId: String) {
        c.update("UPDATE family SET version = version + 1 WHERE id = ?", familyId)
    }

    // ------------------------------------------------------------ семья

    /** Новая семья: создатель — взрослый и владелец (п. 1.2). Человек уже в семье — 409. */
    fun create(c: Connection, personId: String, request: CreateFamilyRequest): FamilyState {
        val familyName = FamilyRules.cleanFamilyName(request.familyName) ?: throw Errors.invalidFamilyName()
        val name = FamilyRules.cleanName(request.name) ?: throw Errors.invalidName()
        // Два нажатия «Создать семью» разом не создают двух семей.
        c.queryOne("SELECT 1 FROM person WHERE id = ? FOR UPDATE", personId) { }
        familyOf(c, personId)?.let { throw Errors.alreadyInFamily(familyName(c, it)) }
        val id = Ids.newId()
        c.update("INSERT INTO family (id, name, owner_id) VALUES (?, ?, ?)", id, familyName, personId)
        c.update(
            "UPDATE person SET family_id = ?, role = ?, name = ?, has_app = true, joined_at = now(), notice = NULL WHERE id = ?",
            id, Role.ADULT.wire, name, personId,
        )
        return state(c, personId)
    }

    fun rename(c: Connection, personId: String, familyName: String): FamilyState {
        val ctx = context(c, personId)
        FamilyRules.renameFamily(ctx.me.person)?.let { throw Errors.forbidden(it) }
        val clean = FamilyRules.cleanFamilyName(familyName) ?: throw Errors.invalidFamilyName()
        c.update("UPDATE family SET name = ? WHERE id = ?", clean, ctx.id)
        touch(c, ctx.id)
        return state(c, personId)
    }

    /**
     * Удалить семью (только владелец): у людей с почтой или телефоном остаются аккаунты без семьи с пометкой,
     * почему семьи нет; профили без телефона, вышедшие, приглашения и журнал семьи стираются.
     */
    fun delete(c: Connection, personId: String): FamilyState {
        val ctx = context(c, personId)
        FamilyRules.deleteFamily(ctx.me.person, ctx.ownerId)?.let { throw Errors.forbidden(it) }
        dissolve(c, ctx.id, ctx.members, notice = "Семью «${ctx.name}» удалил владелец", except = personId)
        return state(c, personId)
    }

    private fun dissolve(c: Connection, familyId: String, members: List<Member>, notice: String, except: String?) {
        for (member in members.filter { it.hasAccount && !it.left }) {
            c.update(
                "UPDATE person SET family_id = NULL, role = NULL, joined_at = NULL, notice = ? WHERE id = ?",
                if (member.id == except) null else notice, member.id,
            )
        }
        // Остальные строки семьи — профили без телефона и вышедшие — без семьи никому не нужны.
        c.update("DELETE FROM person WHERE family_id = ?", familyId)
        // Журнал, приглашения — вместе с семьёй (ON DELETE CASCADE).
        c.update("DELETE FROM family WHERE id = ?", familyId)
    }

    // ------------------------------------------------------------ списки покупок (шаг 3.1)

    /** Новый список; [CreateShopListRequest.id] придумал телефон. Тот же запрос второй раз ничего не меняет. */
    fun createShopList(c: Connection, personId: String, request: CreateShopListRequest): FamilyState {
        val ctx = context(c, personId)
        if (!ShopLists.isValidId(request.id) || request.id == ShopLists.PRODUCTS) throw Errors.badRequest("Неверный номер списка")
        val rows = shopRows(c, ctx.id)
        if (rows.any { it.first == request.id }) return state(c, personId)
        ShopLists.create(ctx.me.person, rows.size - 1)?.let { throw Errors.forbidden(it) }
        val chosen = request.members?.toSet()
        val people = ctx.members.map { it.person }
        ShopLists.changeMembers(ctx.me.person, people, setOf(personId), chosen)?.let { throw Errors.forbidden(it) }
        c.update("INSERT INTO shop_list (family_id, id, members, created_by) VALUES (?, ?, ?, ?)", ctx.id, request.id, chosen?.joinToString(","), personId)
        touch(c, ctx.id)
        return state(c, personId)
    }

    /** Кто видит список [listId]: поменять может тот, кто его видит. */
    fun shopListMembers(c: Connection, personId: String, listId: String, members: List<String>?): FamilyState {
        val ctx = context(c, personId)
        val people = ctx.members.map { it.person }
        val current = shopRows(c, ctx.id).firstOrNull { it.first == listId } ?: throw Errors.shopListNotFound()
        val chosen = members?.toSet()
        ShopLists.changeMembers(ctx.me.person, people, ShopLists.members(people, current.second), chosen)?.let { throw Errors.forbidden(it) }
        c.update(
            "INSERT INTO shop_list (family_id, id, members, created_by) VALUES (?, ?, ?, ?) ON CONFLICT (family_id, id) DO UPDATE SET members = EXCLUDED.members",
            ctx.id, listId, chosen?.joinToString(","), personId,
        )
        touch(c, ctx.id)
        return state(c, personId)
    }

    /** Удалить список и всё, что в нём было (журнал области). «Продукты» не удаляются. */
    fun deleteShopList(c: Connection, personId: String, listId: String): FamilyState {
        val ctx = context(c, personId)
        val people = ctx.members.map { it.person }
        val current = shopRows(c, ctx.id).firstOrNull { it.first == listId } ?: throw Errors.shopListNotFound()
        ShopLists.delete(ctx.me.person, listId, ShopLists.members(people, current.second))?.let { throw Errors.forbidden(it) }
        c.update("DELETE FROM shop_list WHERE family_id = ? AND id = ?", ctx.id, listId)
        c.update("DELETE FROM change_log WHERE family_id = ? AND scope = ?", ctx.id, "shop:$listId")
        touch(c, ctx.id)
        return state(c, personId)
    }

    private fun familyName(c: Connection, familyId: String): String =
        c.queryOne("SELECT name FROM family WHERE id = ?", familyId) { it.getString(1) }.orEmpty()

    // ------------------------------------------------------------ приглашения

    /** Приглашение ссылкой и QR-кодом: одноразовое, на 7 дней; на место профиля — с ролью профиля. */
    fun invite(c: Connection, personId: String, request: InviteRequest): InviteCreated {
        val ctx = context(c, personId)
        FamilyRules.invite(ctx.me.person)?.let { throw Errors.forbidden(it) }
        val role = request.personId?.let { profileId ->
            val profile = ctx.member(profileId)
            FamilyRules.handOver(ctx.me.person, profile.person)?.let { throw Errors.forbidden(it) }
            // На профиль — одно приглашение: новое заменяет прежнее.
            c.update("DELETE FROM invite WHERE person_id = ?", profileId)
            profile.role
        } ?: request.role
        val waiting = c.queryOne("SELECT count(*) FROM invite WHERE family_id = ? AND expires_at > now()", ctx.id) { it.getInt(1) }!!
        if (waiting >= FamilyRules.MAX_INVITES) throw Errors.limit("Ответа ждут уже ${FamilyRules.MAX_INVITES} приглашений — отмените ненужные")
        if (request.personId == null) checkRoom(ctx.members)
        val code = newCode()
        val expires = c.queryOne(
            """
            INSERT INTO invite (family_id, code_hash, role, person_id, created_by, expires_at)
            VALUES (?, ?, ?, ?, ?, now() + make_interval(days => ?)) RETURNING expires_at
            """.trimIndent(),
            ctx.id, hash(code), role.wire, request.personId, personId, FamilyRules.INVITE_DAYS,
        ) { it.getObject(1, OffsetDateTime::class.java).millis() }!!
        touch(c, ctx.id)
        return InviteCreated(Links.invite(code), role, expires, state(c, personId))
    }

    /** Отменить приглашение, которое ждёт ответа (взрослый). */
    fun cancelInvite(c: Connection, personId: String, inviteId: Long): FamilyState {
        val ctx = context(c, personId)
        FamilyRules.invite(ctx.me.person)?.let { throw Errors.forbidden(it) }
        if (c.update("DELETE FROM invite WHERE id = ? AND family_id = ?", inviteId, ctx.id) == 0) throw Errors.inviteNotFound()
        touch(c, ctx.id)
        return state(c, personId)
    }

    /** Что за приглашение — до входа: семья, кто зовёт, роль. Не действует — null. */
    fun preview(c: Connection, code: String): InvitePreview? {
        if (!Links.isCode(code)) return null
        return c.queryOne(
            """
            SELECT f.name, a.name, i.role, p.name FROM invite i
            JOIN family f ON f.id = i.family_id JOIN person a ON a.id = i.created_by LEFT JOIN person p ON p.id = i.person_id
            WHERE i.code_hash = ? AND i.expires_at > now()
            """.trimIndent(),
            hash(code),
        ) { InvitePreview(it.getString(1), it.getString(2), Role.of(it.getString(3)) ?: Role.RELATIVE, it.getString(4)) }
    }

    private class Invite(val id: Long, val familyId: String, val role: Role, val personId: String?)

    /** Действующее приглашение по коду; семья заблокирована до конца транзакции. */
    private fun findInvite(c: Connection, code: String): Invite? {
        if (!Links.isCode(code)) return null
        val familyId = c.queryOne("SELECT family_id FROM invite WHERE code_hash = ?", hash(code)) { it.getString(1) } ?: return null
        lockFamily(c, familyId) ?: return null
        return c.queryOne(
            "SELECT id, family_id, role, person_id FROM invite WHERE code_hash = ? AND expires_at > now() FOR UPDATE",
            hash(code),
        ) { Invite(it.getLong(1), it.getString(2), Role.of(it.getString(3)) ?: Role.RELATIVE, it.getString(4)) }
    }

    /**
     * Принять приглашение вошедшим по почте. Приглашение на профиль — человек становится этим профилем: почта
     * и телефоны переезжают к нему, а в ответе — новый `account.personId`. Человек уже в семье — 409.
     */
    fun join(c: Connection, personId: String, request: JoinRequest): FamilyState {
        val invite = findInvite(c, request.code.trim().lowercase()) ?: throw Errors.inviteNotFound()
        c.queryOne("SELECT 1 FROM person WHERE id = ? FOR UPDATE", personId) { }
        familyOf(c, personId)?.let { throw if (it == invite.familyId) Errors.alreadyHere() else Errors.alreadyInFamily(familyName(c, it)) }
        val members = members(c, invite.familyId)
        c.update("DELETE FROM invite WHERE id = ?", invite.id)
        val joined = if (invite.personId != null) {
            val profile = members.firstOrNull { it.id == invite.personId && !it.left } ?: throw Errors.inviteNotFound()
            moveAccount(c, from = personId, to = profile.id)
            c.update("UPDATE person SET has_app = true, notice = NULL WHERE id = ?", profile.id)
            // Строка без семьи была пустой: ни желаний, ни правок — она больше не нужна.
            c.update("DELETE FROM person WHERE id = ? AND family_id IS NULL", personId)
            profile.id
        } else {
            checkRoom(members)
            val current = c.queryOne("SELECT name FROM person WHERE id = ?", personId) { it.getString(1) }.orEmpty()
            val name = if (request.name.isBlank()) current.ifBlank { throw Errors.invalidName() } else FamilyRules.cleanName(request.name) ?: throw Errors.invalidName()
            c.update(
                "UPDATE person SET family_id = ?, role = ?, name = ?, has_app = true, joined_at = now(), notice = NULL WHERE id = ?",
                invite.familyId, invite.role.wire, name, personId,
            )
            personId
        }
        touch(c, invite.familyId)
        return state(c, joined)
    }

    /**
     * Принять приглашение ребёнка без почты и войти на этом телефоне (01-family п. 1.1: ребёнку почта не нужна).
     * Приглашение взрослого или родственника — 400 `email_needed`: сначала вход по почте.
     */
    fun joinAsChild(c: Connection, request: InviteLoginRequest, client: ClientInfo): LoginResponse {
        val invite = findInvite(c, request.code.trim().lowercase()) ?: throw Errors.inviteNotFound()
        if (invite.role != Role.CHILD) throw Errors.emailNeeded()
        val members = members(c, invite.familyId)
        val personId = if (invite.personId != null) {
            val profile = members.firstOrNull { it.id == invite.personId && !it.left } ?: throw Errors.inviteNotFound()
            c.update("UPDATE person SET has_app = true WHERE id = ?", profile.id)
            profile.id
        } else {
            checkRoom(members)
            val name = FamilyRules.cleanName(request.name) ?: throw Errors.invalidName()
            Ids.newId().also {
                c.update(
                    "INSERT INTO person (id, name, family_id, role, has_app, joined_at) VALUES (?, ?, ?, ?, true, now())",
                    it, name, invite.familyId, Role.CHILD.wire,
                )
            }
        }
        c.update("DELETE FROM invite WHERE id = ?", invite.id)
        touch(c, invite.familyId)
        return accounts.newDevice(c, personId, client, request.deviceName)
    }

    private fun checkRoom(members: List<Member>) {
        if (members.size >= FamilyRules.MAX_PEOPLE) throw Errors.limit("В семье уже ${FamilyRules.MAX_PEOPLE} человек — больше нельзя")
    }

    // ------------------------------------------------------------ вход по QR-коду

    /** QR-код входа без почты на телефоне [targetId]: 10 минут, один телефон; новый заменяет прежний. */
    fun childLoginCode(c: Connection, personId: String, targetId: String): ChildLoginCode {
        val ctx = context(c, personId)
        val target = ctx.member(targetId)
        FamilyRules.childLogin(ctx.me.person, target.person, target.email != null)?.let { throw Errors.forbidden(it) }
        val code = newCode()
        val expires = c.queryOne(
            """
            INSERT INTO login_qr (person_id, code_hash, created_by, expires_at) VALUES (?, ?, ?, now() + make_interval(mins => ?))
            ON CONFLICT (person_id) DO UPDATE SET code_hash = EXCLUDED.code_hash, created_by = EXCLUDED.created_by, expires_at = EXCLUDED.expires_at
            RETURNING expires_at
            """.trimIndent(),
            targetId, hash(code), personId, FamilyRules.CHILD_LOGIN_MINUTES,
        ) { it.getObject(1, OffsetDateTime::class.java).millis() }!!
        return ChildLoginCode(Links.childLogin(code), expires)
    }

    /** Войти по QR-коду: код одноразовый; человек за время кода мог получить почту или уйти — тогда код не действует. */
    fun qrLogin(c: Connection, request: QrLoginRequest, client: ClientInfo): LoginResponse {
        val code = request.code.trim().lowercase()
        if (!Links.isCode(code)) throw Errors.qrNotFound()
        val personId = c.queryOne("SELECT person_id FROM login_qr WHERE code_hash = ? AND expires_at > now()", hash(code)) { it.getString(1) }
            ?: throw Errors.qrNotFound()
        val familyId = familyOf(c, personId) ?: throw Errors.qrNotFound()
        lockFamily(c, familyId) ?: throw Errors.qrNotFound()
        // Код могли использовать, пока ждали блокировку: удалённая строка — значит, уже вошли.
        if (c.update("DELETE FROM login_qr WHERE person_id = ? AND code_hash = ? AND expires_at > now()", personId, hash(code)) == 0) throw Errors.qrNotFound()
        val still = c.queryOne("SELECT email IS NULL FROM person WHERE id = ? AND family_id = ? AND left_at IS NULL", personId, familyId) { it.getBoolean(1) }
        if (still != true) throw Errors.qrNotFound()
        c.update("UPDATE person SET has_app = true WHERE id = ?", personId)
        touch(c, familyId)
        return accounts.newDevice(c, personId, client, request.deviceName)
    }

    // ------------------------------------------------------------ люди

    /** Добавить человека без приложения: его список ведут взрослые, позже его можно «отдать» приглашением. */
    fun addProfile(c: Connection, personId: String, request: ProfileRequest): FamilyState {
        val ctx = context(c, personId)
        FamilyRules.invite(ctx.me.person)?.let { throw Errors.forbidden(it) }
        val name = FamilyRules.cleanName(request.name) ?: throw Errors.invalidName()
        checkRoom(ctx.members)
        c.update(
            "INSERT INTO person (id, name, family_id, role, has_app, joined_at) VALUES (?, ?, ?, ?, false, now())",
            Ids.newId(), name, ctx.id, request.role.wire,
        )
        touch(c, ctx.id)
        return state(c, personId)
    }

    /** Поменять имя или роль человека семьи. */
    fun change(c: Connection, personId: String, targetId: String, change: MemberChange): FamilyState {
        val ctx = context(c, personId)
        val target = ctx.member(targetId)
        change.role?.let { role ->
            FamilyRules.changeRole(ctx.me.person, target.person, role, ctx.ownerId)?.let { throw Errors.forbidden(it) }
            c.update("UPDATE person SET role = ? WHERE id = ?", role.wire, targetId)
        }
        change.name?.let { text ->
            FamilyRules.rename(ctx.me.person, target.person)?.let { throw Errors.forbidden(it) }
            c.update("UPDATE person SET name = ? WHERE id = ?", FamilyRules.cleanName(text) ?: throw Errors.invalidName(), targetId)
        }
        touch(c, ctx.id)
        return state(c, personId)
    }

    /**
     * Удалить из семьи: человек становится «вышел» — его желания остаются семье, а сам он, если у него есть
     * аккаунт, видит «Вас удалили из семьи». [forget] или уже вышедший — стереть и его данные.
     */
    fun remove(c: Connection, personId: String, targetId: String, forget: Boolean): FamilyState {
        val ctx = context(c, personId)
        val target = ctx.member(targetId)
        FamilyRules.remove(ctx.me.person, target.person, ctx.ownerId)?.let { throw Errors.forbidden(it) }
        if (!target.left) moveOut(c, target, notice = "Вас удалили из семьи «${ctx.name}»")
        if (forget || target.left) forget(c, ctx.id, targetId)
        touch(c, ctx.id)
        return state(c, personId)
    }

    /** Выйти из семьи самому; [forget] — стереть и свои желания. В ответе — новый `account.personId`, семьи нет. */
    fun leave(c: Connection, personId: String, forget: Boolean): FamilyState {
        val ctx = context(c, personId)
        FamilyRules.leave(ctx.me.person, ctx.ownerId)?.let { throw Errors.forbidden(it) }
        val fresh = moveOut(c, ctx.me, notice = null) ?: personId
        if (forget) forget(c, ctx.id, personId)
        touch(c, ctx.id)
        return state(c, fresh)
    }

    /** Передать семью другому взрослому со своим телефоном. */
    fun transfer(c: Connection, personId: String, targetId: String): FamilyState {
        val ctx = context(c, personId)
        val target = ctx.member(targetId)
        FamilyRules.transferOwner(ctx.me.person, target.person, ctx.ownerId)?.let { throw Errors.forbidden(it) }
        c.update("UPDATE family SET owner_id = ? WHERE id = ?", targetId, ctx.id)
        touch(c, ctx.id)
        return state(c, personId)
    }

    /**
     * Человек уходит из семьи: его строка остаётся ей с пометкой «вышел», его приглашения и QR-коды гаснут.
     * Аккаунт (почта и телефоны) переезжает в новую строку без семьи — её id и возвращается; нет аккаунта — null.
     */
    private fun moveOut(c: Connection, person: Member, notice: String?): String? {
        c.update("UPDATE person SET left_at = now(), has_app = false WHERE id = ?", person.id)
        c.update("DELETE FROM invite WHERE created_by = ? OR person_id = ?", person.id, person.id)
        c.update("DELETE FROM login_qr WHERE person_id = ? OR created_by = ?", person.id, person.id)
        if (!person.hasAccount) return null
        val fresh = Ids.newId()
        c.update("INSERT INTO person (id, name, notice) VALUES (?, ?, ?)", fresh, person.name, notice)
        moveAccount(c, from = person.id, to = fresh)
        c.update("UPDATE person SET moved_to = ? WHERE id = ?", fresh, person.id)
        return fresh
    }

    /** Почта, телефоны и срок удаления аккаунта переезжают из строки [from] в строку [to]. */
    private fun moveAccount(c: Connection, from: String, to: String) {
        val (email, deleteAt) = c.queryOne("SELECT email, delete_at FROM person WHERE id = ?", from) {
            it.getString(1) to it.getObject(2, OffsetDateTime::class.java)
        }!!
        c.update("UPDATE person SET email = NULL, delete_at = NULL WHERE id = ?", from)
        c.update("UPDATE person SET email = ?, delete_at = ? WHERE id = ?", email, deleteAt, to)
        c.update("UPDATE device SET person_id = ? WHERE person_id = ?", to, from)
        // Из каких семей человек вышел раньше — нужно удалению аккаунта: его желания там тоже удаляются.
        c.update("UPDATE person SET moved_to = ? WHERE moved_to = ?", to, from)
    }

    /** Стереть человека из семьи совсем: строку и всё о нём в журнале (п. 1.6 «Можно удалить и их»). */
    private fun forget(c: Connection, familyId: String, personId: String) {
        Journal.forget(c, familyId, personId)
        c.update("DELETE FROM person WHERE id = ?", personId)
    }

    // ------------------------------------------------------------ удаление аккаунта (п. 1.6)

    /** «Удалить аккаунт»: через 7 дней, до этого можно отменить. Повторное нажатие срок не сдвигает. */
    fun deleteAccount(c: Connection, personId: String): FamilyState {
        c.update(
            "UPDATE person SET delete_at = now() + make_interval(days => ?) WHERE id = ? AND delete_at IS NULL",
            FamilyRules.DELETE_ACCOUNT_DAYS, personId,
        )
        familyOf(c, personId)?.let { touch(c, it) }
        return state(c, personId)
    }

    fun restoreAccount(c: Connection, personId: String): FamilyState {
        c.update("UPDATE person SET delete_at = NULL WHERE id = ?", personId)
        familyOf(c, personId)?.let { touch(c, it) }
        return state(c, personId)
    }

    /** Аккаунты, чей срок удаления подошёл. */
    fun dueForDeletion(c: Connection): List<String> =
        c.query("SELECT id FROM person WHERE delete_at <= now() ORDER BY delete_at") { it.getString(1) }

    /**
     * Удалить аккаунт, чей срок подошёл: телефоны выходят, человек стирается из семьи вместе со своими
     * желаниями — и в тех семьях, из которых вышел раньше. Владелец передаёт семью взрослому, кто в ней дольше
     * всех; такого нет — семья удаляется. Голоса и закрытые папки сейфа добавят шаги подарков и сейфа.
     * Срок успели отменить — ничего. Возвращает, удалён ли.
     */
    fun deleteNow(c: Connection, personId: String): Boolean {
        val familyId = familyOf(c, personId)
        if (familyId != null) lockFamily(c, familyId)
        val due = c.queryOne("SELECT delete_at <= now() FROM person WHERE id = ? FOR UPDATE", personId) { it.getBoolean(1) }
        if (due != true || familyOf(c, personId) != familyId) return false
        if (familyId != null) {
            val members = members(c, familyId)
            val (name, owner) = c.queryOne("SELECT name, owner_id FROM family WHERE id = ?", familyId) { it.getString(1) to it.getString(2) }!!
            if (owner == personId) {
                val heir = FamilyRules.heir(owner, members.map { it.person })
                if (heir == null) {
                    dissolve(c, familyId, members, notice = "Семья «$name» удалена вместе с аккаунтом владельца", except = personId)
                } else {
                    c.update("UPDATE family SET owner_id = ? WHERE id = ?", heir.id, familyId)
                }
            }
            if (familyOf(c, personId) == familyId) {
                Journal.forget(c, familyId, personId)
                touch(c, familyId)
            }
        }
        c.query("SELECT id, family_id FROM person WHERE moved_to = ?", personId) { it.getString(1) to it.getString(2) }.forEach { (old, family) ->
            if (family != null) {
                Journal.forget(c, family, old)
                touch(c, family)
            }
            c.update("DELETE FROM person WHERE id = ?", old)
        }
        c.update("DELETE FROM person WHERE id = ?", personId)
        return true
    }

    /** Чистка устаревших приглашений и QR-кодов. */
    fun purgeCodes(c: Connection): Int =
        c.update("DELETE FROM invite WHERE expires_at < now()") + c.update("DELETE FROM login_qr WHERE expires_at < now()")

    // ------------------------------------------------------------ коды

    /** Код приглашения или входа: 15 случайных байт, 24 знака (`Links`). */
    private fun newCode(): String = Links.encode(ByteArray(15).also(random::nextBytes))

    private fun hash(code: String): ByteArray = MessageDigest.getInstance("SHA-256").digest(code.toByteArray(Charsets.UTF_8))
}

/**
 * Чистка (при запуске и раз в час): удалить аккаунты, чей срок подошёл, — каждый своей транзакцией, — и
 * устаревшие коды. Возвращает, сколько аккаунтов удалено.
 */
fun Families.purge(database: Database): Int {
    database.txBlocking { purgeCodes(it) }
    return database.txBlocking { dueForDeletion(it) }.count { id -> database.txBlocking { deleteNow(it, id) } }
}
