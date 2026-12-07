package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.PullPage
import com.akenory.semsovet.core.sync.PushResult
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.SyncRules
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Сервер глазами телефона. Кто спрашивает, сервер знает по входу (шаг 1.7), поэтому здесь его нет.
 * Настоящий — по сети (шаг 1.9), в тестах — сервер в памяти по тем же правилам [SyncRules].
 */
interface SyncServer {
    suspend fun push(changes: List<Change>): PushResult

    suspend fun pull(since: Long, limit: Int): PullPage

    /** Все правки области — для телефона, которому только что дали к ней доступ. */
    suspend fun backfill(scope: Scope): List<Change>
}

/**
 * Один обмен телефона с сервером (architecture.md п. 3.2–3.3) — то же, что `VirtualPhone.sync` в тестах
 * `shared/core`, на настоящей базе: отправка, выдача страницами, закрытые области стереть, новые догрузить.
 */
class PhoneSync(private val store: LocalStore, private val server: SyncServer, private val pageSize: Int = SyncRules.PULL_MAX) {
    private val running = Mutex()

    suspend fun sync() = running.withLock {
        // 1. Отправка пачками, пока очередь не опустеет. Отклонённую правку сервер не примет и потом —
        //    её область перечитывается с сервера, чтобы на телефоне не осталось того, чего нет у других.
        val rejectedScopes = mutableSetOf<Scope>()
        while (true) {
            val pending = store.pending(SyncRules.PUSH_MAX)
            if (pending.isEmpty()) break
            val batch = SyncRules.pushBatch(pending)
            val result = server.push(batch)
            result.rejected.forEach { (change, _) -> rejectedScopes += change.scope }
            store.sent(batch)
            if (batch.size == pending.size && pending.size < SyncRules.PUSH_MAX) break
        }

        // 2. Выдача страницами: каждая страница ложится в базу вместе с номером выдачи.
        val firstSync = !store.synced()
        var cursor = store.cursor()
        var visible: Set<Scope>
        do {
            val page = server.pull(cursor, pageSize)
            store.receivePage(page.changes, page.next)
            cursor = page.next
            visible = page.visible
        } while (page.hasMore)

        // 3. Области: закрытые и отклонённые стереть, новые и отклонённые видимые догрузить.
        val diff = SyncRules.scopeDiff(store.knownScopes(), visible, firstSync)
        store.replaceScopes(drop = diff.removed + rejectedScopes, known = visible)
        (diff.added + (rejectedScopes intersect visible)).forEach { scope -> store.receiveScope(server.backfill(scope)) }
    }
}
