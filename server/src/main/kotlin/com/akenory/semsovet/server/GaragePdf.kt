package com.akenory.semsovet.server

import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.core.wire.rubles
import org.apache.pdfbox.pdmodel.PDDocument
import org.apache.pdfbox.pdmodel.PDPage
import org.apache.pdfbox.pdmodel.PDPageContentStream
import org.apache.pdfbox.pdmodel.common.PDRectangle
import org.apache.pdfbox.pdmodel.font.PDType0Font
import java.io.ByteArrayOutputStream

/** Отдельный список разрешённых полей. Даже имя авто иногда содержит госномер. */
internal fun Car.serviceBook(costs: Boolean, notes: Boolean): ByteArray = PDDocument().use { doc ->
    val font = checkNotNull(Car::class.java.getResourceAsStream("/inter_regular.ttf")).use { PDType0Font.load(doc, it) }
    var y = 0f
    var stream: PDPageContentStream? = null
    val widths = mutableMapOf<Char, Float>()
    fun line(text: String, size: Float = 11f) {
        fun draw(value: String) {
            if (y < 55f) {
                stream?.close()
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                stream = PDPageContentStream(doc, page)
                y = 780f
            }
            with(checkNotNull(stream)) {
                beginText()
                setFont(font, size)
                newLineAtOffset(44f, y)
                showText(value)
                endText()
            }
            y -= size + 6
        }
        val buffer = StringBuilder()
        var width = 0f
        for (char in text) {
            val units = widths.getOrPut(char) {
                runCatching { font.getStringWidth(char.toString()) }.getOrDefault(-1f)
            }
            val w = (if (units < 0) 1000f else units) * size / 1000
            if (width + w > 505 || char == '\n') {
                draw(buffer.toString())
                buffer.clear()
                width = 0f
            }
            if (char != '\n') {
                buffer.append(if (units < 0) '?' else char)
                width += w
            }
        }
        if (buffer.isNotEmpty()) draw(buffer.toString())
    }
    line("Сервисная книжка", 20f)
    if (notes) line(name, 15f)
    line("Пробег — $km км")
    if (costs) line("Всего — " + rubles(spent()))
    for (entry in entries.sortedByDescending { it.date }) {
        y -= 10
        line(listOfNotNull(entry.date, entry.kind.label, entry.km?.let { "$it км" },
            entry.cost?.takeIf { costs }?.let { rubles(it) }).joinToString("   /   "), 12f)
        if (notes) {
            line(entry.title)
            line(entry.details)
        }
    }
    stream?.close()
    ByteArrayOutputStream().also { doc.save(it) }.toByteArray()
}
