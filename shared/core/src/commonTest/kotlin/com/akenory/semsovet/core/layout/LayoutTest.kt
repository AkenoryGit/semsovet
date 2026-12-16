package com.akenory.semsovet.core.layout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LayoutTest {
    @Test
    fun foldedFoldAndIphoneAreNarrow() {
        assertFalse(Layout.isWide(476f), "сложенный Fold 8")
        assertFalse(Layout.isWide(390f), "iPhone")
        assertFalse(Layout.isWide(440f), "большой iPhone")
    }

    @Test
    fun unfoldedFoldIsWide() {
        assertTrue(Layout.isWide(932f), "разложенный Fold 8")
        assertTrue(Layout.isWide(704f), "разложенный Fold 8, повёрнутый")
    }

    @Test
    fun wideStartsExactlyAt600() {
        assertFalse(Layout.isWide(599.9f))
        assertTrue(Layout.isWide(600f))
    }

    @Test
    fun listPaneIs400OnUnfoldedFold() {
        assertEquals(400f, Layout.listPaneDp(932f - Layout.RAIL_DP))
    }

    @Test
    fun listPaneNeverTakesMoreThanHalf() {
        // Окно 600 dp: справа от вкладок 512, список и карточка — по 256.
        assertEquals(256f, Layout.listPaneDp(600f - Layout.RAIL_DP))
        assertEquals(306f, Layout.listPaneDp(700f - Layout.RAIL_DP))
    }

    @Test
    fun tabsInSpecOrder() {
        assertEquals(
            listOf("Главная", "Покупки", "Подарки", "Меню", "Ещё"),
            Layout.tabs(null).map { it.title },
        )
    }

    @Test
    fun savedTabRestoresOrFallsBackToHome() {
        assertEquals(Tab.GIFTS, Tab.fromSaved("GIFTS"))
        assertEquals(Tab.HOME, Tab.fromSaved("DOCS"))
        assertEquals(Tab.HOME, Tab.fromSaved(null))
    }

    @Test
    fun relativeSeesOnlyGifts() {
        assertEquals(listOf(Tab.GIFTS, Tab.MORE), Layout.tabs(com.akenory.semsovet.core.family.Role.RELATIVE))
        assertEquals(Tab.entries - Tab.GARAGE, Layout.tabs(com.akenory.semsovet.core.family.Role.CHILD))
        assertEquals(Tab.entries - Tab.GARAGE, Layout.tabs(null))
    }
}
