package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.*
import kotlin.test.*
import org.apache.pdfbox.Loader
import org.apache.pdfbox.text.PDFTextStripper

class GaragePdfTest {
    @Test fun exportOptions() {
        val car = Car("a", "me", "Секрет", 800, info = "VIN123", entries = (1..55).map {
            ServiceEntry("$it", "Масло", "2026-03-15", ServiceKind.SERVICE, "Сервис", 500, 12345L)
        })
        for (notes in listOf(false, true)) for (costs in listOf(false, true)) {
            Loader.loadPDF(car.serviceBook(costs, notes)).use {
                assertTrue(it.numberOfPages > 1)
                val text = PDFTextStripper().getText(it)
                assertTrue("Сервисная книжка" in text)
                assertFalse("VIN123" in text)
                assertEquals(notes, "Масло" in text)
                assertEquals(notes, "Секрет" in text)
                assertEquals(costs, "123,45" in text)
            }
        }
    }
}
