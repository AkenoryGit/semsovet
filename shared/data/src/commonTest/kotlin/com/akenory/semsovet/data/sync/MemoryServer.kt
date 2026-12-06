package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.FamilyAccess
import com.akenory.semsovet.core.sync.Logged
import com.akenory.semsovet.core.sync.MergedState
import com.akenory.semsovet.core.sync.PullPage
import com.akenory.semsovet.core.sync.PushResult
import com.akenory.semsovet.core.sync.RecordKey
import com.akenory.semsovet.core.sync.Rejection
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.SyncRules

/** Демо-семья: Паша и Аня — взрослые, Тёма — ребёнок, бабушка Нина — родственница. */
internal val demoPeople = listOf(
    Person("pasha", Role.ADULT),
    Person("anya", Role.ADULT),
    Person("tema", Role.CHILD),
    Person("nina", Role.RELATIVE),
)

/** Сервер в памяти по правилам [SyncRules] — как `VirtualServer` в тестах `shared/core`. */
internal class MemoryServer(var access: FamilyAccess, private val now: () -> Long) {
    val log = mutableListOf<Logged>()

    /** Сервер глазами телефона человека [personId] — как после входа. */
    fun forPerson(personId: String): SyncServer = object : SyncServer {
        override suspend fun push(changes: List<Change>): PushResult {
            require(changes.size <= SyncRules.PUSH_MAX)
            val rejected = mutableListOf<Pair<Change, Rejection>>()
            changes.forEach { change ->
                val problem = SyncRules.check(change, personId, access, now())
                if (problem == null) log += Logged(log.size + 1L, change) else rejected += change to problem
            }
            return PushResult(changes.size - rejected.size, rejected)
        }

        override suspend fun pull(since: Long, limit: Int): PullPage = SyncRules.pull(log, personId, access, since, limit)

        override suspend fun backfill(scope: Scope): List<Change> =
            if (access.canSee(personId, scope)) log.map { it.change }.filter { it.scope == scope } else emptyList()
    }

    /** Записи области после слияния всего журнала — эталон для телефонов. */
    fun state(scope: Scope): Map<RecordKey, Map<String, String?>> =
        MergedState().apply { applyAll(log.map { it.change }.filter { it.scope == scope }) }.snapshot(scope)

    val scopes: Set<Scope> get() = log.mapTo(mutableSetOf()) { it.change.scope }
}
