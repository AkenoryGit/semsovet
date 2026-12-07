package com.akenory.semsovet.core.family

/**
 * Правила семьи (01-family п. 1.2, 1.3, 1.6): кто что может. Общие для сервера и телефона: сервер отказывает
 * по ним с текстом для человека, телефон по ним же прячет то, чего нельзя (выключенное не показываем).
 * Ответ правила — null, если можно, иначе текст отказа. [Person] здесь — как его видит сервер: роль, есть ли
 * у человека свой Семсовет, вышел ли он; владелец семьи — [ownerId].
 */
object FamilyRules {
    /** Сколько дней действует приглашение (одноразовое). */
    const val INVITE_DAYS = 7

    /** Сколько минут действует QR-код входа ребёнка (одноразовый, новый заменяет прежний). */
    const val CHILD_LOGIN_MINUTES = 10

    /** Через сколько дней удаляется аккаунт; до этого удаление можно отменить. */
    const val DELETE_ACCOUNT_DAYS = 7

    /** Людей в семье, вместе с профилями без телефона и вышедшими. */
    const val MAX_PEOPLE = 30

    /** Приглашений, которые ждут ответа, на семью. */
    const val MAX_INVITES = 10

    const val NAME_MAX = 40
    const val FAMILY_NAME_MAX = 60

    private const val GONE = "Этот человек уже не в семье"

    private val Person.activeAdult: Boolean get() = role == Role.ADULT && !left

    /** Пригласить в семью или добавить профиль без приложения. */
    fun invite(actor: Person): String? = if (actor.activeAdult) null else "Приглашать может только взрослый"

    /** Пригласить человека на место профиля [profile]: профиль «отдаётся» ему вместе со списком желаний (п. 1.2). */
    fun handOver(actor: Person, profile: Person): String? = invite(actor) ?: when {
        profile.left -> GONE
        profile.hasApp -> "Этот человек уже пользуется Семсоветом"
        else -> null
    }

    /** Назвать семью по-новому. */
    fun renameFamily(actor: Person): String? = if (actor.activeAdult) null else "Название семьи меняет взрослый"

    /** Поменять роль [target] на [role]. Владелец семьи — всегда взрослый. */
    fun changeRole(actor: Person, target: Person, role: Role, ownerId: String): String? = when {
        !actor.activeAdult -> "Роли меняет взрослый"
        target.left -> GONE
        target.id == ownerId && role != Role.ADULT -> "Владелец семьи — всегда взрослый. Сначала передайте семью другому взрослому"
        else -> null
    }

    /** Поменять имя: своё — каждый, ребёнка и профиля без телефона — ещё и взрослые (как их списки желаний). */
    fun rename(actor: Person, target: Person): String? = when {
        target.left -> GONE
        actor.id == target.id -> null
        actor.activeAdult && (target.role == Role.CHILD || !target.hasApp) -> null
        else -> "Имя меняет сам человек"
    }

    /**
     * Удалить [target] из семьи (его желания остаются с пометкой «вышел») или стереть его данные совсем.
     * Владельца удалить нельзя, себя — тоже: для этого «Выйти из семьи».
     */
    fun remove(actor: Person, target: Person, ownerId: String): String? = when {
        !actor.activeAdult -> "Удалить из семьи может только взрослый"
        target.id == actor.id -> "Чтобы уйти самому — «Выйти из семьи»"
        target.id == ownerId -> "Владельца семьи нельзя удалить"
        else -> null
    }

    /** Выйти из семьи самому. Владелец сначала передаёт семью или удаляет её. */
    fun leave(person: Person, ownerId: String): String? =
        if (person.id == ownerId) "Сначала передайте семью другому взрослому или удалите её" else null

    /** Передать владение: только владелец и только взрослому со своим телефоном. */
    fun transferOwner(actor: Person, target: Person, ownerId: String): String? = when {
        actor.id != ownerId -> "Передать семью может только владелец"
        target.id == actor.id -> "Вы и так владелец семьи"
        target.left || target.role != Role.ADULT || !target.hasApp -> "Семью можно передать только взрослому со своим телефоном"
        else -> null
    }

    /** Удалить семью целиком — только владелец; остальных телефон предупреждает перед удалением. */
    fun deleteFamily(actor: Person, ownerId: String): String? = if (actor.id == ownerId) null else "Удалить семью может только владелец"

    /**
     * QR-код входа без почты на телефоне [target] («Семья → Тёма → Войти на его телефоне», п. 1.1). Показывает
     * взрослый; у кого есть почта, входит по ней — иначе код открыл бы чужой аккаунт с почтой.
     */
    fun childLogin(actor: Person, target: Person, targetHasEmail: Boolean): String? = when {
        !actor.activeAdult -> "Код для входа показывает взрослый"
        target.id == actor.id -> "Вы входите по своей почте"
        target.left -> GONE
        targetHasEmail -> "У этого человека есть почта — пусть войдёт по ней"
        else -> null
    }

    /**
     * Кому перейдёт семья, когда удаляется аккаунт владельца: взрослому со своим телефоном, кто в семье дольше
     * всех ([people] — по порядку вступления). Никого — семья удаляется вместе с аккаунтом.
     */
    fun heir(ownerId: String, people: List<Person>): Person? =
        people.firstOrNull { it.id != ownerId && it.activeAdult && it.hasApp }

    /** Имя человека: одна строка без управляющих знаков, пробелы схлопнуты, 1–[NAME_MAX] знаков; иначе null. */
    fun cleanName(text: String): String? = clean(text, NAME_MAX)

    /** Название семьи — так же, 1–[FAMILY_NAME_MAX] знаков. */
    fun cleanFamilyName(text: String): String? = clean(text, FAMILY_NAME_MAX)

    private fun clean(text: String, max: Int): String? {
        val line = text.map { if (it.isISOControl()) ' ' else it }.joinToString("").trim().replace(Regex("\\s+"), " ")
        return line.takeIf { it.isNotEmpty() && it.length <= max }
    }
}
