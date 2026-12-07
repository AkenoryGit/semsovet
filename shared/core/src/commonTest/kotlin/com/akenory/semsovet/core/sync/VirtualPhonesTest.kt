package com.akenory.semsovet.core.sync

import com.akenory.semsovet.core.family.Role
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * «Виртуальные телефоны» (architecture.md п. 3.3, шаг 1.3): четыре телефона демо-семьи с разными часами
 * делают случайные правки, обмениваются в случайные моменты, взрослые выдают и забирают доступ.
 * В конце у всех одно и то же, у каждого — только разрешённые области, а свои подарки не приходили никогда.
 */
class VirtualPhonesTest {
    private val start = 1_765_000_000_000L

    private fun family() = FamilyAccess(
        people = demoPeople,
        shopLists = mapOf("home" to FamilyAccess.defaultShopMembers(demoPeople), "garage" to setOf("pasha")),
        vaultFolders = mapOf("passports" to setOf("pasha", "anya"), "school" to setOf("anya")),
    )

    private fun phones(time: () -> Long) = listOf(
        VirtualPhone("pasha", "pasha-fold", skewMs = 0, time = time),
        VirtualPhone("anya", "anya-iphone", skewMs = -90_000, time = time),
        VirtualPhone("tema", "tema-iphone", skewMs = 45_000, time = time),
        // Часы бабушкиного телефона отстают на три часа.
        VirtualPhone("nina", "nina-android", skewMs = -3 * 3_600_000L, time = time),
    )

    @Test
    fun randomEditsConvergeAndStayInAllowedScopes() {
        (1..40).forEach { seed -> runFamily(seed) }
    }

    private fun runFamily(seed: Int) {
        val random = Random(seed)
        var time = start
        val server = VirtualServer(family()) { time }
        val phones = phones { time }
        val folders = listOf("passports", "school", "recipes")
        val lists = listOf("home", "garage", "trip")
        val allScopes = listOf(Scope.Family, Scope.Menu) +
            demoPeople.flatMap { listOf(Scope.wish(it.id), Scope.gift(it.id)) } +
            lists.map { Scope.shop(it) } + folders.map { Scope.vault(it) }
        val fields = listOf("title", "price", "note", "on", Change.DELETED)

        repeat(700) {
            time += random.nextLong(0, 4000)
            val phone = phones.random(random)
            when (random.nextInt(100)) {
                in 0..59 -> {
                    // Обычно телефон пишет туда, куда можно; иногда — куда нельзя (старые данные о правах, ошибка в коде).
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
                    phone.edit(scope, entity, "r${random.nextInt(4)}", field, value)
                }
                in 60..87 -> phone.sync(server)
                in 88..95 -> server.access = changeAccess(server.access, random, folders, lists)
                else -> Unit // телефон без сети, время идёт
            }
        }
        repeat(2) { phones.forEach { it.sync(server) } }

        assertTrue(server.log.size > 150, "seed $seed: мало правок дошло до сервера (${server.log.size})")
        val access = server.access
        phones.forEach { phone ->
            val who = "seed $seed, ${phone.personId}"
            assertEquals(access.visibleScopes(phone.personId), phone.known, "$who: известные области")
            assertFalse(Scope.gift(phone.personId) in phone.everReceived, "$who: пришли свои подарки")
            phone.state.scopes.forEach { assertTrue(access.canSee(phone.personId, it), "$who: хранит закрытую область $it") }
            (server.scopes + phone.known).filter { access.canSee(phone.personId, it) }.forEach { scope ->
                assertEquals(server.state(scope), phone.state.snapshot(scope), "$who: область $scope разошлась с сервером")
            }
        }
        val nina = phones.single { it.personId == "nina" }
        assertTrue(
            nina.everReceived.all { it.kind in setOf(ScopeKind.FAMILY, ScopeKind.WISH, ScopeKind.GIFT) },
            "seed $seed: родственнику пришли покупки, меню или сейф",
        )
    }

    /** Взрослый выдаёт или забирает доступ к папке или списку, заводит новые. */
    private fun changeAccess(access: FamilyAccess, random: Random, folders: List<String>, lists: List<String>): FamilyAccess {
        val person = demoPeople.random(random).id
        return if (random.nextBoolean()) {
            val folder = folders.random(random)
            val members = access.vaultFolders[folder].orEmpty()
            val changed = if (person in members) members - person else members + person
            access.copy(vaultFolders = access.vaultFolders + (folder to changed))
        } else {
            val list = lists.random(random)
            val members = access.shopLists[list] ?: FamilyAccess.defaultShopMembers(access.people)
            val changed = if (person in members) members - person else members + person
            access.copy(shopLists = access.shopLists + (list to changed))
        }
    }

    @Test
    fun giftsNeverReachRecipient() {
        var time = start
        val server = VirtualServer(family()) { time }
        val (pasha, anya, tema, nina) = phones { time }
        anya.edit(Scope.wish("anya"), "wish", "plaid", "title", "Плед")
        anya.sync(server)
        pasha.sync(server)
        time += 1000
        pasha.edit(Scope.gift("anya"), "vote", "pasha-plaid", "on", Change.TRUE_TEXT)
        pasha.edit(Scope.gift("anya"), "booking", "plaid", "by", "pasha")
        pasha.sync(server)
        listOf(anya, tema, nina).forEach { it.sync(server) }

        assertFalse(Scope.gift("anya") in anya.everReceived)
        assertEquals(setOf(Scope.wish("anya")), anya.state.scopes)
        assertEquals(server.state(Scope.gift("anya")), tema.state.snapshot(Scope.gift("anya")))
        assertEquals(server.state(Scope.gift("anya")), nina.state.snapshot(Scope.gift("anya")))
    }

    @Test
    fun revokedScopeIsErasedAndGrantedIsLoadedWhole() {
        var time = start
        val server = VirtualServer(family()) { time }
        val (pasha, anya, tema, _) = phones { time }
        tema.sync(server)
        anya.edit(Scope.vault("school"), "vault_entry", "diary", "payload", "{\"title\":\"Дневник\"}")
        anya.sync(server)
        tema.sync(server)
        assertTrue(tema.state.scopes.isEmpty(), "до выдачи доступа папка не приходит")

        server.access = server.access.copy(vaultFolders = server.access.vaultFolders + ("school" to setOf("anya", "tema")))
        tema.sync(server)
        assertEquals(server.state(Scope.vault("school")), tema.state.snapshot(Scope.vault("school")))

        server.access = server.access.copy(vaultFolders = server.access.vaultFolders + ("school" to setOf("anya")))
        time += 1000
        tema.edit(Scope.vault("school"), "vault_entry", "diary", "payload", "{}")
        tema.sync(server)
        assertFalse(Scope.vault("school") in tema.state.scopes, "доступ забрали — папка стёрта")
        pasha.sync(server)
        assertFalse(Scope.vault("school") in pasha.state.scopes)
        assertEquals(1, server.state(Scope.vault("school")).size)
    }

    @Test
    fun laterEditWinsDespiteLaggingClock() {
        var time = start
        val server = VirtualServer(family()) { time }
        val (pasha, anya, _, nina) = phones { time }
        pasha.edit(Scope.Family, "profile", "nina", "sizes", "M")
        pasha.sync(server)
        time += 60_000
        nina.sync(server)
        nina.edit(Scope.Family, "profile", "nina", "sizes", "L") // часы Нины на три часа позади
        nina.sync(server)
        pasha.sync(server)
        anya.sync(server)
        listOf(pasha, anya, nina).forEach { phone ->
            val fields = phone.state.snapshot(Scope.Family).values.single()
            assertEquals("L", fields["sizes"], phone.personId)
        }
    }

    @Test
    fun rejectedEditIsRolledBackOnPhone() {
        var time = start
        val server = VirtualServer(family()) { time }
        val (pasha, _, tema, _) = phones { time }
        pasha.edit(Scope.wish("pasha"), "wish", "drill", "title", "Дрель")
        pasha.sync(server)
        tema.sync(server)
        time += 1000
        tema.edit(Scope.wish("pasha"), "wish", "drill", "title", "Робот") // чужой список взрослого — нельзя
        tema.sync(server)
        assertEquals("Дрель", tema.state.snapshot(Scope.wish("pasha")).values.single()["title"])
        assertEquals(Role.CHILD, demoPeople.single { it.id == "tema" }.role)
    }

    @Test
    fun outboxSendsOnlyLastValueOfField() {
        val clock = HlcClock("a", { 1000 })
        val scope = Scope.gift("anya")
        val pending = List(100) { Change(scope, "pool_share", "p1", "amount", "$it", clock.tick()) } +
            Change(scope, "pool_share", "p1", "note", "на Озоне дешевле", clock.tick())
        val sent = SyncRules.compact(pending)
        assertEquals(listOf("99", "на Озоне дешевле"), sent.map { it.value })
    }

    /** Отправка делится по размеру: записи сейфа до 64 КБ не собьют предел сервера в 4 МБ (шаг 1.9а). */
    @Test
    fun pushBatchKeepsUnderSizeLimit() {
        val clock = HlcClock("a", { 1000 })
        val small = List(600) { Change(Scope.Menu, "want", "w$it", "title", "Сырники", clock.tick()) }
        assertEquals(SyncRules.PUSH_MAX, SyncRules.pushBatch(small).size)

        val big = "я".repeat(SyncRules.VALUE_MAX)
        val vault = List(50) { Change(Scope.vault("docs"), "vault_entry", "e$it", "payload", big, clock.tick()) }
        val batch = SyncRules.pushBatch(vault)
        assertEquals(10, batch.size)
        assertEquals(vault.take(10), batch)
        assertEquals(1, SyncRules.pushBatch(vault, maxBytes = 1).size, "хотя бы одна правка уходит всегда")
        assertEquals(emptyList(), SyncRules.pushBatch(emptyList()))
    }

    @Test
    fun pullSkipsHiddenButMovesCursor() {
        val access = family()
        val log = listOf(
            Logged(1, Change(Scope.gift("anya"), "vote", "v1", "on", Change.TRUE_TEXT, Hlc(1, 0, "p"))),
            Logged(2, Change(Scope.gift("anya"), "vote", "v2", "on", Change.TRUE_TEXT, Hlc(2, 0, "p"))),
        )
        val page = SyncRules.pull(log, "anya", access, since = 0)
        assertTrue(page.changes.isEmpty())
        assertEquals(2, page.next)
        assertFalse(page.hasMore)
    }
}
