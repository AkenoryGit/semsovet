package com.akenory.semsovet.core.family

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** Правила семьи (01-family п. 1.2–1.3, 1.6) на демо-семье: Паша — владелец, Аня — взрослая, Тёма, Нина, Лёва. */
class FamilyRulesTest {
    private val pasha = Person("pasha", Role.ADULT)
    private val anya = Person("anya", Role.ADULT)
    private val tema = Person("tema", Role.CHILD)
    private val nina = Person("nina", Role.RELATIVE)
    private val leva = Person("leva", Role.CHILD, hasApp = false)
    private val gone = Person("gone", Role.ADULT, hasApp = false, left = true)
    private val owner = pasha.id

    @Test
    fun onlyAdultsInviteAndAddProfiles() {
        assertNull(FamilyRules.invite(pasha))
        assertNull(FamilyRules.invite(anya))
        assertEquals("Приглашать может только взрослый", FamilyRules.invite(tema))
        assertNotNull(FamilyRules.invite(nina))
        assertNotNull(FamilyRules.invite(gone))
        assertNull(FamilyRules.handOver(anya, leva))
        assertEquals("Этот человек уже пользуется Семсоветом", FamilyRules.handOver(anya, tema))
        assertNotNull(FamilyRules.handOver(anya, gone))
        assertNotNull(FamilyRules.handOver(nina, leva))
    }

    @Test
    fun rolesChangeByAdultsOwnerStaysAdult() {
        assertNull(FamilyRules.changeRole(anya, tema, Role.ADULT, owner))
        assertNull(FamilyRules.changeRole(anya, anya, Role.RELATIVE, owner), "взрослый может понизить и себя")
        assertNull(FamilyRules.changeRole(anya, pasha, Role.ADULT, owner))
        assertEquals(
            "Владелец семьи — всегда взрослый. Сначала передайте семью другому взрослому",
            FamilyRules.changeRole(pasha, pasha, Role.CHILD, owner),
        )
        assertEquals("Роли меняет взрослый", FamilyRules.changeRole(nina, tema, Role.ADULT, owner))
        assertNotNull(FamilyRules.changeRole(tema, tema, Role.ADULT, owner))
        assertNotNull(FamilyRules.changeRole(anya, gone, Role.CHILD, owner))
    }

    @Test
    fun namesLikeWishLists() {
        assertNull(FamilyRules.rename(nina, nina))
        assertNull(FamilyRules.rename(anya, tema))
        assertNull(FamilyRules.rename(anya, leva))
        assertEquals("Имя меняет сам человек", FamilyRules.rename(anya, pasha))
        assertNotNull(FamilyRules.rename(anya, nina))
        assertNotNull(FamilyRules.rename(nina, tema))
        assertNotNull(FamilyRules.rename(anya, gone))
    }

    @Test
    fun removeLeaveAndOwnership() {
        assertNull(FamilyRules.remove(anya, nina, owner))
        assertNull(FamilyRules.remove(anya, gone, owner), "стереть данные вышедшего")
        assertEquals("Владельца семьи нельзя удалить", FamilyRules.remove(anya, pasha, owner))
        assertEquals("Чтобы уйти самому — «Выйти из семьи»", FamilyRules.remove(anya, anya, owner))
        assertNotNull(FamilyRules.remove(tema, leva, owner))

        assertNull(FamilyRules.leave(nina, owner))
        assertNull(FamilyRules.leave(anya, owner))
        assertEquals("Сначала передайте семью другому взрослому или удалите её", FamilyRules.leave(pasha, owner))

        assertNull(FamilyRules.transferOwner(pasha, anya, owner))
        assertEquals("Передать семью может только владелец", FamilyRules.transferOwner(anya, anya, owner))
        assertNotNull(FamilyRules.transferOwner(pasha, pasha, owner))
        listOf(tema, nina, gone, Person("ghost", Role.ADULT, hasApp = false)).forEach {
            assertEquals("Семью можно передать только взрослому со своим телефоном", FamilyRules.transferOwner(pasha, it, owner), it.id)
        }

        assertNull(FamilyRules.deleteFamily(pasha, owner))
        assertEquals("Удалить семью может только владелец", FamilyRules.deleteFamily(anya, owner))
        assertNull(FamilyRules.renameFamily(anya))
        assertNotNull(FamilyRules.renameFamily(nina))
    }

    @Test
    fun childLoginOnlyWithoutEmail() {
        assertNull(FamilyRules.childLogin(anya, tema, targetHasEmail = false))
        assertNull(FamilyRules.childLogin(anya, leva, targetHasEmail = false), "профиль без телефона получает свой телефон")
        assertNull(FamilyRules.childLogin(anya, nina, targetHasEmail = false), "бабушка без почты — тоже по QR")
        assertEquals("У этого человека есть почта — пусть войдёт по ней", FamilyRules.childLogin(anya, nina, targetHasEmail = true))
        assertEquals("Код для входа показывает взрослый", FamilyRules.childLogin(nina, tema, targetHasEmail = false))
        assertNotNull(FamilyRules.childLogin(anya, anya, targetHasEmail = false))
        assertNotNull(FamilyRules.childLogin(anya, gone, targetHasEmail = false))
    }

    @Test
    fun heirIsLongestAdultWithPhone() {
        assertEquals(anya, FamilyRules.heir(owner, listOf(pasha, gone, tema, leva, Person("ghost", Role.ADULT, hasApp = false), anya, Person("oleg", Role.ADULT))))
        assertNull(FamilyRules.heir(owner, listOf(pasha, tema, nina, leva)), "взрослых нет — семья удаляется")
    }

    @Test
    fun namesAreOneTidyLine() {
        assertEquals("Паша", FamilyRules.cleanName("  Паша \n"))
        assertEquals("Бабушка Нина", FamilyRules.cleanName("Бабушка\t\tНина"))
        assertNull(FamilyRules.cleanName("   "))
        assertNull(FamilyRules.cleanName("Я".repeat(FamilyRules.NAME_MAX + 1)))
        assertEquals("Я".repeat(FamilyRules.NAME_MAX), FamilyRules.cleanName("Я".repeat(FamilyRules.NAME_MAX)))
        assertEquals("Семья Ивановых", FamilyRules.cleanFamilyName(" Семья  Ивановых "))
        assertNull(FamilyRules.cleanFamilyName("С".repeat(FamilyRules.FAMILY_NAME_MAX + 1)))
    }

    @Test
    fun rolesByWireName() {
        Role.entries.forEach { assertEquals(it, Role.of(it.wire)) }
        assertNull(Role.of("owner"))
        assertNull(Role.of(null))
        assertEquals(listOf("Взрослый", "Ребёнок", "Родственник"), Role.entries.map { it.title })
    }
}
