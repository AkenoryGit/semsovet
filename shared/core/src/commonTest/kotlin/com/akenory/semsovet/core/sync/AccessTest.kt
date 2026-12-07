package com.akenory.semsovet.core.sync

import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Демо-семья: Паша и Аня — взрослые, Тёма — ребёнок, Нина — родственник, Лёва — профиль без телефона. */
internal val demoPeople = listOf(
    Person("pasha", Role.ADULT),
    Person("anya", Role.ADULT),
    Person("tema", Role.CHILD),
    Person("nina", Role.RELATIVE),
    Person("leva", Role.CHILD, hasApp = false),
)

class AccessTest {
    private val access = FamilyAccess(
        people = demoPeople,
        shopLists = mapOf("home" to FamilyAccess.defaultShopMembers(demoPeople), "garage" to setOf("pasha")),
        vaultFolders = mapOf("passports" to setOf("pasha", "anya"), "school" to setOf("anya", "tema", "nina")),
    )

    @Test
    fun nobodySeesOwnGifts() {
        demoPeople.forEach { person ->
            assertFalse(access.canSee(person.id, Scope.gift(person.id)), "${person.id} видит свои подарки")
            assertFalse(Scope.gift(person.id) in access.visibleScopes(person.id))
        }
        assertTrue(access.canSee("anya", Scope.gift("pasha")))
        assertTrue(access.canSee("tema", Scope.gift("anya")), "ребёнок голосует за подарок маме")
        assertTrue(access.canSee("nina", Scope.gift("tema")), "родственник видит голоса и брони")
    }

    @Test
    fun relativeSeesOnlyFamilyAndGifts() {
        val kinds = access.visibleScopes("nina").mapTo(mutableSetOf()) { it.kind }
        assertEquals(setOf(ScopeKind.FAMILY, ScopeKind.WISH, ScopeKind.GIFT), kinds)
        assertFalse(access.canSee("nina", Scope.vault("school")), "родственнику сейф недоступен даже с выданным доступом")
    }

    @Test
    fun shopAndVaultFollowMembership() {
        assertTrue(access.canSee("tema", Scope.shop("home")))
        assertFalse(access.canSee("tema", Scope.shop("garage")))
        assertFalse(access.canSee("nina", Scope.shop("home")))
        assertTrue(access.canSee("tema", Scope.vault("school")))
        assertFalse(access.canSee("tema", Scope.vault("passports")))
        assertEquals(setOf("pasha", "anya", "tema", "leva"), FamilyAccess.defaultShopMembers(demoPeople))
    }

    @Test
    fun wishListsAreEditedByOwnerAndAdultsForChildren() {
        assertTrue(access.canWrite("anya", Scope.wish("anya")))
        assertFalse(access.canWrite("pasha", Scope.wish("anya")), "взрослый не правит чужой взрослый список")
        assertTrue(access.canWrite("pasha", Scope.wish("tema")), "название за ребёнка допишут взрослые")
        assertTrue(access.canWrite("tema", Scope.wish("tema")))
        assertTrue(access.canWrite("anya", Scope.wish("leva")), "профиль без телефона ведут взрослые")
        assertFalse(access.canWrite("nina", Scope.wish("leva")))
        assertFalse(access.canWrite("tema", Scope.wish("pasha")))
    }

    /** Вышедшая Аня (01-family п. 1.6): сама ничего не видит, её список виден семье, но не правится. */
    @Test
    fun leftPersonKeepsWishesButSeesNothing() {
        val people = demoPeople.map { if (it.id == "anya") it.copy(hasApp = false, left = true) else it }
        val left = FamilyAccess(people, shopLists = mapOf("home" to FamilyAccess.defaultShopMembers(people)))
        assertTrue(left.visibleScopes("anya").isEmpty())
        assertFalse(left.canSee("anya", Scope.Family))
        assertTrue(left.canSee("pasha", Scope.wish("anya")))
        assertFalse(left.canWrite("anya", Scope.wish("anya")))
        assertFalse(left.canWrite("pasha", Scope.wish("anya")), "список вышедшего остаётся как был")
        assertFalse("anya" in FamilyAccess.defaultShopMembers(people))
    }

    @Test
    fun strangerSeesNothing() {
        assertTrue(access.visibleScopes("stranger").isEmpty())
        assertFalse(access.canSee("stranger", Scope.Family))
    }

    @Test
    fun serverRejectsWrongScopeAndForeignWrites() {
        fun vote(scope: Scope, wall: Long = 1000) = Change(scope, "vote", "v1", "on", Change.TRUE_TEXT, Hlc(wall, 0, "x"))
        assertNull(SyncRules.check(vote(Scope.gift("anya")), "pasha", access, 1000))
        assertEquals(Rejection.WRONG_SCOPE, SyncRules.check(vote(Scope.wish("anya")), "pasha", access, 1000))
        assertEquals(Rejection.NO_ACCESS, SyncRules.check(vote(Scope.gift("anya")), "anya", access, 1000))
        assertEquals(
            Rejection.CLOCK_AHEAD,
            SyncRules.check(vote(Scope.gift("anya"), wall = 1000 + SyncRules.MAX_AHEAD_MS + 1), "pasha", access, 1000),
        )
        val unknown = Change(Scope.Family, "secret", "s1", "x", null, Hlc(1, 0, "x"))
        assertEquals(Rejection.UNKNOWN_ENTITY, SyncRules.check(unknown, "pasha", access, 1000))
        val badField = Change(Scope.Family, "profile", "p1", "Bad Field", null, Hlc(1, 0, "x"))
        assertEquals(Rejection.BAD_FIELD, SyncRules.check(badField, "pasha", access, 1000))
    }

    @Test
    fun scopeKeysRoundTrip() {
        listOf(Scope.Family, Scope.Menu, Scope.wish("anya"), Scope.gift("tema"), Scope.shop("home"), Scope.vault("passports"))
            .forEach { assertEquals(it, Scope.parse(it.key)) }
        assertNull(Scope.parse("gift"))
        assertNull(Scope.parse("family:anya"))
        assertNull(Scope.parse("party:x"))
    }

    @Test
    fun everyEntityHasScope() {
        assertTrue(Entities.all.all { Entities.scopeKindOf(it) != null })
        assertTrue(Entities.all.all { Change.isValidField(it) })
    }
}
