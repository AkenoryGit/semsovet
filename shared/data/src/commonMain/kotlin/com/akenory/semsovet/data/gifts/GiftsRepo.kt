package com.akenory.semsovet.data.gifts

import com.akenory.semsovet.core.gifts.GiftIdeas
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.SecretEdit
import com.akenory.semsovet.core.gifts.SecretRecord
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

/**
 * Подарки на этом телефоне (этап 2). Шаг 2.1 — список желаний человека: запись `wish` в области
 * `wish:<человек>`; правки ложатся в базу сразу и уходят обменом. Шаг 2.3 — списки семьи. Голоса, брони и прочее тайное — шаг 2.4,
 * в области `gift:<человек>`.
 */
class GiftsRepo internal constructor(private val session: Session) {
    /** Желания [personId] по важности; база стёрта (вышли, сменили семью) — пусто. */
    fun wishes(personId: String): Flow<List<Wish>> =
        flow { emitAll(session.store().observe(Scope.wish(personId), Wishes.ENTITY)) }
            .map { records -> Wishes.sorted(records.map { Wishes.parse(it.id, it.fields) }) }
            .catch { emit(emptyList()) }

    /** Желания нескольких людей сразу — для карточек людей в «Подарках» (шаг 2.3): человек → его желания. */
    fun wishesOf(personIds: List<String>): Flow<Map<String, List<Wish>>> =
        if (personIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(personIds.map { id -> wishes(id).map { id to it } }) { pairs -> pairs.toMap() }
        }

    /** Добавить ([before] == null) или изменить желание: уходят только изменённые поля. */
    suspend fun save(personId: String, before: Wish?, after: Wish) {
        val changes = Wishes.changes(before, after)
        if (changes.isNotEmpty()) session.store().edit(Scope.wish(personId), Wishes.ENTITY, after.id, changes)
    }

    suspend fun delete(personId: String, id: String) = session.store().delete(Scope.wish(personId), Wishes.ENTITY, id)

    /** Перетащили: меняется позиция только этого желания. */
    suspend fun move(personId: String, id: String, position: String) =
        session.store().edit(Scope.wish(personId), Wishes.ENTITY, id, mapOf(Wishes.POSITION to position))

    /**
     * Тайные записи о подарках [recipientId] (шаг 2.4): голоса, брони, доли, комментарии, «куплено». На телефоне
     * самого получателя их нет вовсе — сервер их не присылает, здесь всегда пусто.
     */
    fun secrets(recipientId: String): Flow<List<SecretRecord>> =
        combine(GiftSecrets.ENTITIES.map { entity -> secretFlow(recipientId, entity) }) { parts -> parts.flatMap { it } }

    /** Тайное нескольких людей сразу — для «Вы ещё не голосовали» на карточках людей. */
    fun secretsOf(personIds: List<String>): Flow<Map<String, List<SecretRecord>>> =
        if (personIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(personIds.map { id -> secrets(id).map { id to it } }) { pairs -> pairs.toMap() }
        }

    /** Записать тайные правки в область получателя: в базу сразу, на сервер — обменом. */
    suspend fun apply(recipientId: String, edits: List<SecretEdit>) =
        edits.forEach { session.store().edit(Scope.gift(recipientId), it.entity, it.id, it.fields) }

    /** Тайные идеи для [recipientId] (шаг 2.7): у самого получателя — всегда пусто, сервер их не присылает. */
    fun ideas(recipientId: String): Flow<List<Wish>> =
        flow { emitAll(session.store().observe(Scope.gift(recipientId), GiftIdeas.ENTITY)) }
            .map { records -> GiftIdeas.sorted(records.map { Wishes.parse(it.id, it.fields) }) }
            .catch { emit(emptyList()) }

    fun ideasOf(personIds: List<String>): Flow<Map<String, List<Wish>>> =
        if (personIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(personIds.map { id -> ideas(id).map { id to it } }) { pairs -> pairs.toMap() }
        }

    /** Добавить или изменить идею — в тайную область получателя. */
    suspend fun saveIdea(recipientId: String, before: Wish?, after: Wish) {
        val changes = Wishes.changes(before, after)
        if (changes.isNotEmpty()) session.store().edit(Scope.gift(recipientId), GiftIdeas.ENTITY, after.id, changes)
    }

    suspend fun deleteIdea(recipientId: String, id: String) = session.store().delete(Scope.gift(recipientId), GiftIdeas.ENTITY, id)

    /** Что сервер нашёл по ссылке [link] (шаг 2.8); нет связи или ничего — null. */
    suspend fun preview(link: String): LinkPreview? =
        (session.authorized { api, token -> api.linkPreview(token, Wishes.url(link)) } as? Outcome.Ok)?.value
            ?.takeIf { it.title != null || it.image != null || it.price != null }

    private fun secretFlow(recipientId: String, entity: String): Flow<List<SecretRecord>> =
        flow { emitAll(session.store().observe(Scope.gift(recipientId), entity)) }
            .map { records -> records.map { SecretRecord(entity, it.id, it.fields) } }
            .catch { emit(emptyList()) }
}
