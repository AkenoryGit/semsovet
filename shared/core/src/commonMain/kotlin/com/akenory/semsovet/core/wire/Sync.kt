package com.akenory.semsovet.core.wire

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Hlc
import com.akenory.semsovet.core.sync.PullPage
import com.akenory.semsovet.core.sync.PushResult
import com.akenory.semsovet.core.sync.Rejection
import com.akenory.semsovet.core.sync.Scope
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------- обмен (шаг 1.9, architecture.md п. 3.2–3.4)
// Адреса и ошибки — server/README.md. Кто спрашивает, сервер знает по токену; семья — его семья.

/** Адреса обмена. */
object SyncPaths {
    const val PUSH_PATH = "/sync/push"
    const val PULL_PATH = "/sync/pull"
    const val SCOPE_PATH = "/sync/scope"
    const val LIVE_PATH = "/sync/live"

    /** Сообщение `/sync/live`: «есть новое — заберите». Содержимого в нём нет. */
    const val NEW_SIGNAL = "new"
}

/** Правка в пути: область и метка — строками, как в журнале (`gift:anya`, метка HLC). */
@Serializable
data class WireChange(
    val scope: String,
    val entity: String,
    val id: String,
    val field: String,
    val value: String? = null,
    val hlc: String,
) {
    /** Правка; `null` — область или метка испорчены. */
    fun change(): Change? {
        val scope = Scope.parse(scope) ?: return null
        val hlc = Hlc.decode(hlc) ?: return null
        return Change(scope, entity, id, field, value, hlc)
    }

    companion object {
        fun of(change: Change) =
            WireChange(change.scope.key, change.entity, change.id, change.field, change.value, change.hlc.encode())
    }
}

/** `POST /sync/push`: до [com.akenory.semsovet.core.sync.SyncRules.PUSH_MAX] правок. */
@Serializable
data class PushRequest(val changes: List<WireChange>)

/** Правка, которую сервер не принял, и почему — имя [Rejection]. */
@Serializable
data class RejectedChange(val change: WireChange, val reason: String)

/** Ответ на отправку: сколько принято и что отклонено. Принятые получили номера журнала. */
@Serializable
data class PushResponse(val accepted: Int, val rejected: List<RejectedChange> = emptyList()) {
    /** То же для `PhoneSync`; испорченные правки пропускаются — их область неизвестна. */
    fun result(): PushResult = PushResult(
        accepted,
        rejected.mapNotNull { r ->
            r.change.change()?.let { it to (Rejection.entries.firstOrNull { e -> e.name == r.reason } ?: Rejection.BAD_FIELD) }
        },
    )
}

/**
 * `GET /sync/pull?since=N&limit=M` — страница выдачи (см. [PullPage]). [familyVersion] — версия состава семьи:
 * изменилась — телефон перечитывает `/family`. Человек не в семье получает пустую страницу без областей.
 */
@Serializable
data class PullResponse(
    val changes: List<WireChange>,
    val next: Long,
    val hasMore: Boolean,
    val visible: List<String>,
    val familyVersion: Long? = null,
) {
    fun page(): PullPage = PullPage(
        changes = changes.mapNotNull { it.change() },
        next = next,
        hasMore = hasMore,
        visible = visible.mapNotNullTo(mutableSetOf()) { Scope.parse(it) },
    )
}

/** `GET /sync/scope?scope=gift:anya` — все правки области, которую телефону только что открыли. */
@Serializable
data class ScopeChanges(val scope: String, val changes: List<WireChange>)
