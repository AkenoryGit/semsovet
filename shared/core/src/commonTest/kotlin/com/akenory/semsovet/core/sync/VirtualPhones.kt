package com.akenory.semsovet.core.sync

/**
 * Сервер в памяти по правилам [SyncRules]: журнал с номерами, проверка правок, выдача по областям.
 * Настоящий сервер (шаги 1.5, 1.9) хранит то же в PostgreSQL и проверяет теми же правилами.
 */
internal class VirtualServer(var access: FamilyAccess, private val now: () -> Long) {
    val log = mutableListOf<Logged>()

    fun push(writerId: String, changes: List<Change>): PushResult {
        require(changes.size <= SyncRules.PUSH_MAX)
        val rejected = mutableListOf<Pair<Change, Rejection>>()
        changes.forEach { change ->
            val problem = SyncRules.check(change, writerId, access, now())
            if (problem == null) log += Logged(log.size + 1L, change) else rejected += change to problem
        }
        return PushResult(changes.size - rejected.size, rejected)
    }

    fun pull(viewerId: String, since: Long, limit: Int): PullPage = SyncRules.pull(log, viewerId, access, since, limit)

    /** Область целиком — для телефона, которому только что дали к ней доступ. */
    fun backfill(viewerId: String, scope: Scope): List<Change> =
        if (access.canSee(viewerId, scope)) log.map { it.change }.filter { it.scope == scope } else emptyList()

    /** Записи области после слияния всего журнала — эталон для телефонов. */
    fun state(scope: Scope): Map<RecordKey, Map<String, String?>> =
        MergedState().apply { applyAll(log.map { it.change }.filter { it.scope == scope }) }.snapshot(scope)

    val scopes: Set<Scope> get() = log.mapTo(mutableSetOf()) { it.change.scope }
}

/**
 * Телефон в памяти: свои часы (могут спешить или отставать), записи после слияния, очередь отправки,
 * номер последней увиденной правки и известные области. Так же будет работать база телефона (шаг 1.4).
 */
internal class VirtualPhone(val personId: String, node: String, skewMs: Long, time: () -> Long, private val pageSize: Int = 7) {
    val clock = HlcClock(node, { time() + skewMs })
    val state = MergedState()
    val outbox = mutableListOf<Change>()
    var cursor = 0L
        private set
    var known: Set<Scope> = emptySet()
        private set

    /** Все области, из которых телефону когда-либо приходили правки, — даже если потом их стёрли. */
    val everReceived = mutableSetOf<Scope>()
    private var synced = false

    fun edit(scope: Scope, entity: String, id: String, field: String, value: String?) {
        val change = Change(scope, entity, id, field, value, clock.tick())
        state.apply(change)
        outbox += change
    }

    fun sync(server: VirtualServer) {
        // 1. Отправка: последняя правка каждого поля, пачками.
        val sending = SyncRules.compact(outbox)
        val rejectedScopes = mutableSetOf<Scope>()
        sending.chunked(SyncRules.PUSH_MAX).forEach { batch ->
            server.push(personId, batch).rejected.forEach { (change, _) -> rejectedScopes += change.scope }
        }
        outbox.clear()

        // 2. Выдача страницами, пока есть новое.
        val firstSync = !synced
        var visible: Set<Scope>
        do {
            val page = server.pull(personId, cursor, pageSize)
            page.changes.forEach { receive(it) }
            cursor = page.next
            visible = page.visible
        } while (page.hasMore)
        synced = true

        // 3. Области: закрытые стереть, новые догрузить. Отклонённую правку сервер не принял — область
        //    перечитывается с сервера, чтобы на телефоне не осталось того, чего нет у других.
        val diff = SyncRules.scopeDiff(known, visible, firstSync)
        (diff.removed + rejectedScopes).forEach { state.dropScope(it) }
        (diff.added + (rejectedScopes intersect visible)).forEach { scope -> server.backfill(personId, scope).forEach { receive(it) } }
        known = visible
    }

    private fun receive(change: Change) {
        everReceived += change.scope
        clock.receive(change.hlc)
        state.apply(change)
    }
}
