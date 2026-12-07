package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.Entities
import com.akenory.semsovet.core.sync.FamilyAccess
import com.akenory.semsovet.core.sync.PullPage
import com.akenory.semsovet.core.sync.PushResult
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.ScopeKind
import com.akenory.semsovet.data.db.testDatabase
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.test.runTest

/**
 * «Виртуальные телефоны» на настоящей базе (шаг 1.4): то же, что `VirtualPhonesTest` в `shared/core`,
 * но каждый телефон — база SQLite с [LocalStore] и [PhoneSync]. В конце базы совпадают с сервером,
 * в каждой — только разрешённые области, а свои подарки телефону не приходили ни разу.
 */
class DbPhonesTest {
    private val start = 1_765_000_000_000L

    /** Телефон: данные, обмен и все области, из которых ему когда-либо приходили правки. */
    private class Phone(val personId: String, val store: LocalStore, server: MemoryServer, pageSize: Int) {
        val everReceived = mutableSetOf<Scope>()
        val sync = PhoneSync(store, recording(server.forPerson(personId)), pageSize)

        private fun recording(inner: SyncServer) = object : SyncServer {
            override suspend fun push(changes: List<Change>): PushResult = inner.push(changes)
            override suspend fun pull(since: Long, limit: Int): PullPage =
                inner.pull(since, limit).also { page -> page.changes.forEach { everReceived += it.scope } }
            override suspend fun backfill(scope: Scope): List<Change> =
                inner.backfill(scope).also { changes -> changes.forEach { everReceived += it.scope } }
        }
    }

    private fun family() = FamilyAccess(
        people = demoPeople,
        shopLists = mapOf("home" to FamilyAccess.defaultShopMembers(demoPeople), "garage" to setOf("pasha")),
        vaultFolders = mapOf("passports" to setOf("pasha", "anya"), "school" to setOf("anya")),
    )

    private suspend fun phones(server: MemoryServer, time: () -> Long): List<Phone> =
        listOf("pasha" to 0L, "anya" to -90_000L, "tema" to 45_000L, "nina" to -3 * 3_600_000L).map { (person, skew) ->
            Phone(person, LocalStore.open(testDatabase()) { time() + skew }, server, pageSize = 7)
        }

    @Test
    fun randomEditsConvergeAndStayInAllowedScopes() = runTest(timeout = 5.minutes) {
        (1..8).forEach { seed -> runFamily(seed) }
    }

    private suspend fun runFamily(seed: Int) {
        val random = Random(seed)
        var time = start
        val server = MemoryServer(family()) { time }
        val phones = phones(server) { time }
        val folders = listOf("passports", "school", "recipes")
        val lists = listOf("home", "garage", "trip")
        val allScopes = listOf(Scope.Family, Scope.Menu) +
            demoPeople.flatMap { listOf(Scope.wish(it.id), Scope.gift(it.id)) } +
            lists.map { Scope.shop(it) } + folders.map { Scope.vault(it) }
        val fields = listOf("title", "price", "note", "on", Change.DELETED)

        repeat(300) {
            time += random.nextLong(0, 4000)
            val phone = phones.random(random)
            when (random.nextInt(100)) {
                in 0..59 -> {
                    // Обычно туда, куда можно; иногда — куда нельзя: сервер отклонит, телефон откатит.
                    val scope = if (random.nextInt(10) > 0) {
                        allScopes.filter { server.access.canWrite(phone.personId, it) }.random(random)
                    } else {
                        allScopes.random(random)
                    }
                    val entity = Entities.all.filter { Entities.scopeKindOf(it) == scope.kind }.random(random)
                    val field = fields.random(random)
                    val value = when {
                        field == Change.DELETED -> if (random.nextBoolean()) Change.TRUE_TEXT else null
                        random.nextInt(10) == 0 -> null
                        else -> "v${random.nextInt(1000)}"
                    }
                    phone.store.edit(scope, entity, "r${random.nextInt(4)}", mapOf(field to value))
                }
                in 60..87 -> phone.sync.sync()
                in 88..95 -> server.access = changeAccess(server.access, random, folders, lists)
                else -> Unit
            }
        }
        repeat(2) { phones.forEach { it.sync.sync() } }

        assertTrue(server.log.size > 60, "seed $seed: мало правок дошло до сервера (${server.log.size})")
        val access = server.access
        phones.forEach { phone ->
            val who = "seed $seed, ${phone.personId}"
            assertEquals(access.visibleScopes(phone.personId), phone.store.knownScopes(), "$who: известные области")
            assertFalse(Scope.gift(phone.personId) in phone.everReceived, "$who: пришли свои подарки")
            assertEquals(0, phone.store.pending(1).size, "$who: очередь не опустела")
            phone.store.storedScopes().forEach { assertTrue(access.canSee(phone.personId, it), "$who: в базе закрытая область $it") }
            (server.scopes + phone.store.knownScopes()).filter { access.canSee(phone.personId, it) }.forEach { scope ->
                assertEquals(server.state(scope), phone.store.snapshot(scope), "$who: область $scope разошлась с сервером")
            }
        }
        val nina = phones.single { it.personId == "nina" }
        assertTrue(
            nina.everReceived.all { it.kind in setOf(ScopeKind.FAMILY, ScopeKind.WISH, ScopeKind.GIFT) },
            "seed $seed: родственнику пришли покупки, меню или сейф",
        )
    }

    /** Взрослый выдаёт или забирает доступ к папке или списку. */
    private fun changeAccess(access: FamilyAccess, random: Random, folders: List<String>, lists: List<String>): FamilyAccess {
        val person = demoPeople.random(random).id
        return if (random.nextBoolean()) {
            val folder = folders.random(random)
            val members = access.vaultFolders[folder].orEmpty()
            access.copy(vaultFolders = access.vaultFolders + (folder to if (person in members) members - person else members + person))
        } else {
            val list = lists.random(random)
            val members = access.shopLists[list] ?: FamilyAccess.defaultShopMembers(access.people)
            access.copy(shopLists = access.shopLists + (list to if (person in members) members - person else members + person))
        }
    }

    @Test
    fun votesAndBookingsNeverReachRecipientDatabase() = runTest {
        var time = start
        val server = MemoryServer(family()) { time }
        val (pasha, anya, tema, nina) = phones(server) { time }
        anya.store.edit(Scope.wish("anya"), "wish", "plaid", mapOf("title" to "Плед"))
        anya.sync.sync()
        pasha.sync.sync()
        time += 1000
        pasha.store.edit(Scope.gift("anya"), "vote", "pasha-plaid", mapOf("on" to Change.TRUE_TEXT))
        pasha.store.edit(Scope.gift("anya"), "booking", "plaid", mapOf("by" to "pasha"))
        tema.sync.sync()
        tema.store.edit(Scope.gift("anya"), "vote", "tema-plaid", mapOf("on" to Change.TRUE_TEXT))
        tema.store.edit(Scope.gift("anya"), "gift_comment", "c1", mapOf("text" to "на Озоне дешевле"))
        listOf(pasha, tema, anya, nina, pasha, anya).forEach { it.sync.sync() }

        assertFalse(Scope.gift("anya") in anya.everReceived, "правки подарков Ане не отправлялись")
        assertEquals(setOf(Scope.wish("anya")), anya.store.storedScopes(), "в базе Ани только её желания")
        assertEquals(4, server.state(Scope.gift("anya")).size)
        listOf(pasha, tema, nina).forEach { assertEquals(server.state(Scope.gift("anya")), it.store.snapshot(Scope.gift("anya"))) }
    }

    @Test
    fun revokedFolderIsErasedWithUnsentEdits() = runTest {
        var time = start
        val server = MemoryServer(family()) { time }
        val (pasha, anya, _, _) = phones(server) { time }
        anya.store.edit(Scope.vault("passports"), "vault_entry", "p1", mapOf("payload" to "{\"title\":\"Паспорт\"}"))
        anya.sync.sync()
        pasha.sync.sync()
        assertEquals(server.state(Scope.vault("passports")), pasha.store.snapshot(Scope.vault("passports")))

        // Паша правит папку без сети, а Аня тем временем забирает у него доступ.
        pasha.store.edit(Scope.vault("passports"), "vault_entry", "p1", mapOf("payload" to "{\"title\":\"Паспорт Паши\"}"))
        server.access = server.access.copy(vaultFolders = server.access.vaultFolders + ("passports" to setOf("anya")))
        time += 1000
        pasha.sync.sync()

        assertFalse(Scope.vault("passports") in pasha.store.storedScopes(), "папка стёрта")
        assertEquals(0, pasha.store.pending(1).size, "неотправленное в папке тоже стёрто")
        assertEquals("{\"title\":\"Паспорт\"}", server.state(Scope.vault("passports")).values.single()["payload"], "правка без доступа не прошла")
    }
}
