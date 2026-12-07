package com.akenory.semsovet.data.account

import com.akenory.semsovet.core.family.FamilyLink
import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.wire.ChildLoginCode
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.core.wire.InviteCreated
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.WireJson
import com.akenory.semsovet.data.net.SemsovetApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Приглашение до ответа: код из ссылки и куда зовут. */
data class Invitation(val code: String, val preview: InvitePreview)

/**
 * Семья вошедшего (01-family п. 1.2–1.3, 1.6, шаг 1.8а): состав с сервера (`server/README.md` → «Семья»).
 * Каждый ответ, меняющий семью, приносит её новое состояние — оно в [state] и в хранилище телефона, чтобы
 * без связи приложение знало, есть ли семья. Пропала семья или сменился человек — данные телефона стираются.
 */
class FamilyRepo internal constructor(private val session: Session, private val box: SecretBox) {
    private val _state = MutableStateFlow(cached())

    /** Семья, как её последний раз прислал сервер; null — ещё не узнали (первый запуск без связи). */
    val state: StateFlow<FamilyState?> = _state.asStateFlow()

    /** При запуске и при открытии «Семьи»: свежий состав. */
    suspend fun refresh(): Outcome<FamilyState> = change { api, token -> api.family(token) }

    /** «Создать семью»: своё имя и название, создатель — владелец. */
    suspend fun create(familyName: String, name: String): Outcome<FamilyState> {
        val person = FamilyRules.cleanName(name) ?: return Outcome.Failed(Session.FORM, NAME_WRONG)
        val title = FamilyRules.cleanFamilyName(familyName) ?: return Outcome.Failed(Session.FORM, FAMILY_NAME_WRONG)
        return change { api, token -> api.createFamily(token, title, person) }
    }

    /** «Настройки семьи»: новое название. */
    suspend fun rename(familyName: String): Outcome<FamilyState> {
        val title = FamilyRules.cleanFamilyName(familyName) ?: return Outcome.Failed(Session.FORM, FAMILY_NAME_WRONG)
        return change { api, token -> api.renameFamily(token, title) }
    }

    /** «Удалить семью» (владелец): сразу, у остальных — «Семью «…» удалил владелец». */
    suspend fun delete(): Outcome<FamilyState> = change { api, token -> api.deleteFamily(token) }

    /** «Пригласить» с ролью [role] или на место профиля без телефона [personId]: ссылка показывается один раз. */
    suspend fun invite(role: Role, personId: String? = null): Outcome<InviteCreated> {
        val result = session.authorized { api, token -> api.invite(token, role, personId) }
        if (result is Outcome.Ok) apply(result.value.state)
        return result
    }

    /** «Ждут ответа → Отменить». */
    suspend fun cancelInvite(id: Long): Outcome<FamilyState> = change { api, token -> api.cancelInvite(token, id) }

    /**
     * Вставили ссылку (или сообщение с ней целиком) либо отсканировали QR-код: куда зовут. Код входа без почты здесь не годится —
     * его сканируют на экране входа.
     */
    suspend fun preview(text: String): Outcome<Invitation> {
        val link = Links.find(text) ?: return Outcome.Failed(Session.FORM, LINK_WRONG)
        if (link !is FamilyLink.Invite) return Outcome.Failed(Session.FORM, LOGIN_LINK)
        return session.open { api -> Invitation(link.code, api.invitePreview(link.code)) }
    }

    /** «Войти в семью»: принять приглашение; [name] — если ещё не назвались. */
    suspend fun join(code: String, name: String): Outcome<FamilyState> {
        val needsName = session.account()?.name.isNullOrBlank()
        val person = if (needsName) (FamilyRules.cleanName(name) ?: return Outcome.Failed(Session.FORM, NAME_WRONG)) else ""
        return change { api, token -> api.join(token, code, person) }
    }

    /** «Добавить без приложения»: профиль, который ведут взрослые. */
    suspend fun addProfile(name: String, role: Role): Outcome<FamilyState> {
        val person = FamilyRules.cleanName(name) ?: return Outcome.Failed(Session.FORM, NAME_WRONG)
        return change { api, token -> api.addProfile(token, person, role) }
    }

    /** Имя и роль человека; null — не менять. */
    suspend fun changeMember(id: String, name: String? = null, role: Role? = null): Outcome<FamilyState> {
        val person = name?.let { FamilyRules.cleanName(it) ?: return Outcome.Failed(Session.FORM, NAME_WRONG) }
        return change { api, token -> api.changeMember(token, id, person, role) }
    }

    /** «Удалить из семьи»: человек остаётся «вышел»; [forget] — стереть и его желания. */
    suspend fun remove(id: String, forget: Boolean = false): Outcome<FamilyState> = change { api, token -> api.removeMember(token, id, forget) }

    /** «Войти на его телефоне»: QR-код на 10 минут для человека без почты. */
    suspend fun childLogin(id: String): Outcome<ChildLoginCode> = session.authorized { api, token -> api.childLogin(token, id) }

    /** «Выйти из семьи»; [forget] — стереть и свои желания. Данные семьи на телефоне стираются. */
    suspend fun leave(forget: Boolean = false): Outcome<FamilyState> = change { api, token -> api.leave(token, forget) }

    /** «Передать семью» взрослому со своим телефоном. */
    suspend fun transferOwner(personId: String): Outcome<FamilyState> = change { api, token -> api.transferOwner(token, personId) }

    /** «Удалить аккаунт»: через 7 дней, до этого можно отменить. */
    suspend fun deleteAccount(): Outcome<FamilyState> = change { api, token -> api.deleteAccount(token) }

    /** «Отменить» удаление аккаунта. */
    suspend fun restoreAccount(): Outcome<FamilyState> = change { api, token -> api.restoreAccount(token) }

    private suspend fun change(block: suspend (SemsovetApi, String) -> FamilyState): Outcome<FamilyState> {
        val result = session.authorized(block)
        if (result is Outcome.Ok) apply(result.value)
        return result
    }

    /** Новое состояние семьи: пропала или сменилась семья — стереть данные прежней; сменился человек — тоже. */
    private suspend fun apply(state: FamilyState) {
        val before = _state.value
        if (before != null && before.family?.id != state.family?.id) session.wipeData()
        session.accountChanged(state.account)
        _state.value = state
        box.write(Session.FAMILY, WireJson.encodeToString(FamilyState.serializer(), state))
    }

    /** Вышли или вошли заново: семьи прежнего входа больше нет. */
    internal fun clear() {
        _state.value = null
        box.write(Session.FAMILY, null)
    }

    private fun cached(): FamilyState? = box.read(Session.FAMILY)?.let {
        runCatching { WireJson.decodeFromString(FamilyState.serializer(), it) }.getOrNull()
    }

    companion object {
        const val NAME_WRONG = "Напишите имя — до ${FamilyRules.NAME_MAX} знаков"
        const val FAMILY_NAME_WRONG = "Напишите название — до ${FamilyRules.FAMILY_NAME_MAX} знаков"
        const val LINK_WRONG = "Это не ссылка-приглашение Семсовета"
        const val LOGIN_LINK = "Это код для входа без почты — его сканируют на экране входа"
    }
}
