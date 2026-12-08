package com.akenory.semsovet.core.shop

import com.akenory.semsovet.core.family.Person
import com.akenory.semsovet.core.family.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class ShopListsTest {
    private val pasha = Person("pasha", Role.ADULT)
    private val anya = Person("anya", Role.ADULT)
    private val tema = Person("tema", Role.CHILD)
    private val nina = Person("nina", Role.RELATIVE)
    private val gone = Person("gone", Role.ADULT, left = true)
    private val people = listOf(pasha, anya, tema, nina, gone)

    @Test
    fun everyoneButRelativesByDefault() {
        assertEquals(setOf("pasha", "anya", "tema"), ShopLists.members(people, null))
        // Выбранные вручную — без родственников, вышедших и чужих.
        assertEquals(setOf("pasha"), ShopLists.members(people, setOf("pasha", "nina", "gone", "stranger")))
    }

    @Test
    fun relativesDoNotShop() {
        assertNotNull(ShopLists.create(nina, 0))
        assertNull(ShopLists.create(tema, 0))
        assertEquals("В семье уже 20 списков — удалите ненужный", ShopLists.create(pasha, ShopLists.MAX_LISTS))
    }

    @Test
    fun membersAreChangedByThoseWhoSeeTheList() {
        val mine = setOf("pasha")
        assertNull(ShopLists.changeMembers(pasha, people, mine, setOf("pasha", "anya")))
        assertNull(ShopLists.changeMembers(pasha, people, mine, null))
        assertEquals("Этот список вам не виден", ShopLists.changeMembers(anya, people, mine, setOf("anya")))
        assertEquals("Родственникам видны только подарки", ShopLists.changeMembers(pasha, people, mine, setOf("pasha", "nina")))
        assertEquals("Этого человека нет в семье", ShopLists.changeMembers(pasha, people, mine, setOf("pasha", "gone")))
        assertEquals("Себя из списка не убрать — иначе он у вас пропадёт", ShopLists.changeMembers(pasha, people, mine, setOf("anya")))
    }

    @Test
    fun productsStay() {
        val all = setOf("pasha", "anya", "tema")
        assertEquals("«Продукты» удалить нельзя — их можно переименовать", ShopLists.delete(pasha, ShopLists.PRODUCTS, all))
        assertNull(ShopLists.delete(tema, "garage", all))
        assertEquals("Этот список вам не виден", ShopLists.delete(pasha, "garage", setOf("anya")))
    }
}
