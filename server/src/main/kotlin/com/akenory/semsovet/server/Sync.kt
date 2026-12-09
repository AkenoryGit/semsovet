package com.akenory.semsovet.server

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Rejection
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.SyncRules
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.PullResponse
import com.akenory.semsovet.core.wire.PushRequest
import com.akenory.semsovet.core.wire.PushResponse
import com.akenory.semsovet.core.wire.RejectedChange
import com.akenory.semsovet.core.wire.ScopeChanges
import com.akenory.semsovet.core.wire.SyncPaths
import com.akenory.semsovet.core.wire.WireChange
import io.ktor.server.request.receive
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.websocket.webSocket
import io.ktor.websocket.CloseReason
import io.ktor.websocket.Frame
import io.ktor.websocket.close
import java.sql.Connection
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

/**
 * Обмен (шаг 1.9, architecture.md п. 3.2–3.3): правки проверяет [SyncRules.check], выдачу фильтрует
 * [SyncRules.pull] — те же правила, что в тестах «виртуальных телефонов». Права — из таблиц семьи
 * ([Families.access]): записи `gift:<человек>` этому человеку не уходят никогда.
 */
class Sync(private val families: Families) {
    /** Принять правки человека [personId]: годные — в журнал его семьи, остальные — с причиной. */
    fun push(c: Connection, personId: String, changes: List<WireChange>, serverNow: Long): Pair<String, Pushed> {
        val family = families.familyOf(c, personId) ?: throw Errors.noFamily()
        val access = families.access(c, family)
        val accepted = mutableListOf<Change>()
        val rejected = mutableListOf<RejectedChange>()
        for (wire in changes) {
            val change = wire.change()
            val reason = if (change != null) SyncRules.check(change, personId, access, serverNow) else Rejection.BAD_FIELD
            if (change != null && reason == null) accepted += change else rejected += RejectedChange(wire, (reason ?: Rejection.BAD_FIELD).name)
        }
        if (accepted.isNotEmpty()) Journal.append(c, family, personId, accepted)
        return family to Pushed(PushResponse(accepted.size, rejected), accepted.mapTo(mutableSetOf()) { it.scope })
    }

    /**
     * Страница выдачи после номера [since]. Скрытые от человека правки пропускаются, но номер идёт дальше них;
     * [limit] — сколько строк журнала просмотреть, поэтому полная страница значит «может быть ещё».
     */
    fun pull(c: Connection, personId: String, since: Long, limit: Int): PullResponse {
        val family = families.familyOf(c, personId) ?: return PullResponse(emptyList(), since, hasMore = false, visible = emptyList())
        val access = families.access(c, family)
        val rows = Journal.after(c, family, since, limit)
        val page = SyncRules.pull(rows, personId, access, since, limit)
        return PullResponse(
            changes = page.changes.map(WireChange::of),
            next = page.next,
            hasMore = rows.size == limit,
            visible = page.visible.map { it.key }.sorted(),
            familyVersion = families.version(c, family),
        )
    }

    /** Все правки области — телефону, которому её только что открыли. Не видна — 403. */
    fun scope(c: Connection, personId: String, scope: Scope): ScopeChanges {
        val family = families.familyOf(c, personId) ?: throw Errors.noFamily()
        if (!families.access(c, family).canSee(personId, scope)) throw Errors.forbidden("Эта область вам не видна")
        return ScopeChanges(scope.key, Journal.scope(c, family, scope).map(WireChange::of))
    }

    /** Итог отправки: ответ телефону и какие области изменились — для «есть новое». */
    class Pushed(val response: PushResponse, val scopes: Set<Scope>)
}

/**
 * «Есть новое» для открытых приложений (architecture.md п. 3.4): по семье, без содержимого. [Event.scopes] —
 * какие области изменились (`null` — изменилась сама семья: состав, роли); телефону, который правку прислал,
 * и человеку, которому видны только `gift:<он сам>`, сообщение не уходит.
 */
class Live(private val onEvent: (Event) -> Unit = {}) {
    class Event(val family: String, val fromDevice: Long?, val scopes: Set<Scope>?)

    private val events = MutableSharedFlow<Event>(extraBufferCapacity = 256, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Сколько открытых приложений слушают сейчас (для тестов и журнала). */
    val listeners get() = events.subscriptionCount

    /** Есть новое: открытым приложениям — сразу, свёрнутым — тихим пушем ([PushQueue], шаг 1.9б). */
    fun notify(family: String, fromDevice: Long? = null, scopes: Set<Scope>? = null) {
        val event = Event(family, fromDevice, scopes)
        events.tryEmit(event)
        onEvent(event)
    }

    fun of(family: String, device: Long, personId: String) = events.filter { e -> e.family == family && wakes(e, device, personId) }

    companion object {
        /**
         * Будить ли телефон [device] человека [personId] событием [e]: не тот, что прислал правку, и не того, кому
         * изменилось только `gift:<он сам>` — иначе он узнал бы, что про его подарки что-то решают.
         */
        fun wakes(e: Event, device: Long, personId: String): Boolean =
            e.fromDevice != device && !(e.scopes != null && e.scopes.all { it == Scope.gift(personId) })
    }
}

/** Самая большая отправка правок, байт: 500 правок, у сейфа — до 64 КБ каждая; телефон делит очередь сам. */
const val SYNC_BODY_BYTES = 4L * 1024 * 1024

fun Route.sync(s: Services) {
    post(SyncPaths.PUSH_PATH) {
        val device = call.device(s)
        val request = call.receive<PushRequest>()
        if (request.changes.size > SyncRules.PUSH_MAX) throw Errors.badRequest("Не больше ${SyncRules.PUSH_MAX} правок за раз")
        val now = System.currentTimeMillis()
        val (family, pushed) = s.database.tx { s.sync.push(it, device.personId, request.changes, now) }
        if (pushed.scopes.isNotEmpty()) s.live.notify(family, device.deviceId, pushed.scopes)
        call.respond(pushed.response)
    }

    get(SyncPaths.PULL_PATH) {
        val device = call.device(s)
        val since = call.request.queryParameters["since"]?.toLongOrNull()?.coerceAtLeast(0) ?: 0
        val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, SyncRules.PULL_MAX) ?: SyncRules.PULL_MAX
        call.respond(s.database.tx { s.sync.pull(it, device.personId, since, limit) })
    }

    get(SyncPaths.SCOPE_PATH) {
        val device = call.device(s)
        val scope = call.request.queryParameters["scope"]?.let(Scope::parse) ?: throw Errors.badRequest("Не та область")
        call.respond(s.database.tx { s.sync.scope(it, device.personId, scope) })
    }

    // Пока приложение открыто: «new», как только в семье есть новое. Вход — те же заголовки, что у запросов;
    // не пустили — сокет закрывается с кодом ошибки в причине, а телефон узнает подробности обычным запросом.
    webSocket(SyncPaths.LIVE_PATH) {
        val device = try {
            call.device(s)
        } catch (e: ApiException) {
            close(CloseReason(CloseReason.Codes.VIOLATED_POLICY, e.code))
            return@webSocket
        }
        val family = s.database.tx { s.families.familyOf(it, device.personId) }
        if (family == null) {
            close(CloseReason(CloseReason.Codes.NORMAL, ErrorCodes.NO_FAMILY))
            return@webSocket
        }
        val sender = launch { s.live.of(family, device.deviceId, device.personId).collect { send(Frame.Text(SyncPaths.NEW_SIGNAL)) } }
        try {
            for (frame in incoming) {
                // Телефон ничего не присылает; пинги отвечает сам Ktor.
            }
        } finally {
            sender.cancel()
        }
    }
}
