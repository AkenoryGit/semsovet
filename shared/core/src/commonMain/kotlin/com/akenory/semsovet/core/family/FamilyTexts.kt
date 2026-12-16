package com.akenory.semsovet.core.family

import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.wire.FamilyInfo
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.core.wire.PendingInvite
import kotlinx.datetime.TimeZone

/**
 * Подписи экранов семьи (01-family п. 1.2–1.3, 1.6, шаг 1.8а): кто есть кто, до какого дня ждёт приглашение,
 * куда зовут. Время — миллисекунды UTC, день — в поясе телефона.
 */
object FamilyTexts {
    /**
     * Подпись человека в «Семье»: «Вы · взрослый, владелец», «Взрослый», «Ребёнок · без своего телефона»,
     * «Родственник · подарки и доступные машины», «Взрослый · удалится 14.12», «Вышел из семьи».
     */
    fun memberSubtitle(member: MemberInfo, meId: String, ownerId: String, zone: TimeZone): String {
        if (member.left) return "Вышел из семьи"
        val role = if (member.id == meId) "Вы · ${member.role.title.lowercase()}" else member.role.title
        val parts = mutableListOf(if (member.id == ownerId) "$role, владелец" else role)
        when {
            !member.hasApp -> parts += "без своего телефона"
            member.role == Role.RELATIVE -> parts += "подарки и доступные машины"
        }
        member.deleteAt?.let { parts += "удалится ${dayMonth(it, zone)}" }
        return parts.joinToString(" · ")
    }

    /** «4 человека» — без вышедших. */
    fun people(family: FamilyInfo): String = Plural.count(family.members.count { !it.left }, "человек", "человека", "человек")

    /** «Семья Ивановых · 4 человека». */
    fun summary(family: FamilyInfo): String = "${family.name} · ${people(family)}"

    /** «до вс 13.12». */
    fun until(millis: Long, zone: TimeZone): String = "до ${Dates.short(Dates.day(millis, zone))}"

    /** «14.12». */
    fun dayMonth(millis: Long, zone: TimeZone): String = Dates.short(Dates.day(millis, zone)).substringAfter(' ')

    /** Строка «Ждут ответа»: заголовок и подпись. На место профиля — его имя: «Тёма» и «Ребёнок · до вс 13.12». */
    fun inviteRow(invite: PendingInvite, members: List<MemberInfo>, zone: TimeZone): Pair<String, String> {
        val profile = invite.personId?.let { id -> members.firstOrNull { it.id == id } }
        return if (profile != null) {
            profile.name to "${invite.role.title} · ${until(invite.expiresAt, zone)}"
        } else {
            invite.role.title to until(invite.expiresAt, zone)
        }
    }

    /** «Приглашение для взрослого». */
    fun inviteTitle(role: Role): String = "Приглашение для " + when (role) {
        Role.ADULT -> "взрослого"
        Role.CHILD -> "ребёнка"
        Role.RELATIVE -> "родственника"
    }

    /** Что даёт роль — под её названием в «Кого пригласить?» и в смене роли. */
    fun roleHint(role: Role): String = when (role) {
        Role.ADULT -> "Всё: подарки, покупки, меню. Документы — по доступу к папке. Может приглашать."
        Role.CHILD -> "Подарки, покупки и меню. Войти можно по QR-коду, без почты."
        Role.RELATIVE -> "Подарки и гараж. Видны свои машины и те, к которым дали доступ."
    }

    /**
     * Куда зовут, до ответа: «Паша зовёт вас в «Семью Ивановых»». Название «Семья …» склоняется, другое
     * ставится как есть: «в семью «Ивановы»».
     */
    fun invitation(preview: InvitePreview): String = "${preview.invitedBy} зовёт вас ${into(preview.familyName)}"

    /** Под приглашением: «Роль — взрослый» и, если отдают профиль, «Профиль «Тёма» станет вашим, с его желаниями». */
    fun invitationDetails(preview: InvitePreview): String {
        val role = "Роль — ${preview.role.title.lowercase()}"
        val profile = preview.personName?.let { "Профиль «$it» станет вашим, с его желаниями." }
        return listOfNotNull("$role.", profile).joinToString(" ")
    }

    /** «в «Семью Ивановых»», «в семью «Ивановы»». */
    fun into(familyName: String): String {
        val name = familyName.trim()
        return if (name.startsWith("Семья ")) "в «Семью ${name.removePrefix("Семья ")}»" else "в семью «$name»"
    }

    /** Полоса в «Ещё»: «Аккаунт удалится 14.12». */
    fun accountDeletes(deleteAt: Long, zone: TimeZone): String = "Аккаунт удалится ${dayMonth(deleteAt, zone)}"

    /**
     * Перед «Удалить семью»: кого это коснётся — «Аня, Тёма и Нина останутся без семьи», для одного —
     * «Аня останется без семьи»; никого — null.
     */
    fun deleteFamilyWarning(family: FamilyInfo, meId: String): String? {
        val others = family.members.filter { !it.left && it.id != meId }.map { it.name }
        if (others.isEmpty()) return null
        val names = if (others.size == 1) others[0] else others.dropLast(1).joinToString(", ") + " и " + others.last()
        return if (others.size == 1) "$names останется без семьи" else "$names останутся без семьи"
    }
}
