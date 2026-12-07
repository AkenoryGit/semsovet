package com.akenory.semsovet.core.wire

import com.akenory.semsovet.core.sync.Scope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FileRulesTest {
    @Test
    fun photoFitsLongSide() {
        // Снимок 4000 × 3000 → 1600 × 1200, вертикальный 3000 × 4000 → 1200 × 1600.
        assertEquals(1600 to 1200, FileRules.fit(4000, 3000, FileRules.PHOTO_PX))
        assertEquals(1200 to 1600, FileRules.fit(3000, 4000, FileRules.PHOTO_PX))
        // Миниатюра скриншота 1080 × 2400 → 144 × 320.
        assertEquals(144 to 320, FileRules.fit(1080, 2400, FileRules.THUMB_PX))
        // Маленькая картинка не растягивается, узкая полоска не схлопывается в ноль.
        assertEquals(800 to 600, FileRules.fit(800, 600, FileRules.PHOTO_PX))
        assertEquals(1 to 1600, FileRules.fit(2, 5000, FileRules.PHOTO_PX))
    }

    @Test
    fun refAndLimits() {
        val ref = FileRef("0123456789abcdef0123456789abcdef", 12_345, "f".repeat(64))
        assertEquals(ref, FileRef.decode(ref.encode()))
        assertNull(FileRef.decode("not-a-file"))
        assertTrue(FileRules.isId(ref.id))
        assertFalse(FileRules.isId("../etc/passwd"))
        assertEquals(FileRules.PHOTO_MAX, FileRules.maxBytes(Scope.wish("pasha")))
        assertEquals("image/jpeg", FileRules.type("image/JPEG; q=1"))
        assertEquals("application/octet-stream", FileRules.type("text/html"))
    }
}
