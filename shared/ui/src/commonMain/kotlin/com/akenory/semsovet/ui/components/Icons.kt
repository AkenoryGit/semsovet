package com.akenory.semsovet.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Значки экранов — те же контуры, что в макетах (`docs/design/canvas/mock.py`, IC): сетка 24, линия 2,
 * скруглённые концы. Цвет задаёт Icon(tint).
 */
object Icons {
    val Back = outline("Назад", "M15 5l-7 7 7 7")
    val Chevron = outline("Открыть", "M9 5l7 7-7 7")
    val Mail = outline("Почта", rect(3f, 5f, 18f, 14f, 2f), "M3.5 6.5l8.5 6.5 8.5-6.5")
    val Phone = outline("Телефон", rect(7f, 3f, 10f, 18f, 2.5f), "M11 18h2")
    val User = outline("Человек", circle(12f, 8f, 3.5f), "M5 20a7 7 0 0 1 14 0")
    val UserPlus = outline("Пригласить", circle(10f, 8f, 3.5f), "M3 20a7 7 0 0 1 14 0", "M19 8v6M16 11h6")
    val Sliders = outline("Настройки", "M4 7h10M18 7h2M4 17h4M12 17h8", circle(16f, 7f, 2f), circle(10f, 17f, 2f))
    val Copy = outline("Скопировать", rect(8f, 8f, 12f, 12f, 2f), "M16 8V6a2 2 0 0 0-2-2H6a2 2 0 0 0-2 2v8a2 2 0 0 0 2 2h2")
    val Share = outline("Поделиться", "M12 3v12", "M8 7l4-4 4 4", "M5 12v7a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2v-7")
    val Qr = outline("QR-код", rect(4f, 4f, 6f, 6f, 1f), rect(14f, 4f, 6f, 6f, 1f), rect(4f, 14f, 6f, 6f, 1f), "M14 14h2v2M20 14v6h-4M14 18v2")
    val Link = outline("Ссылка", "M10 14a4 4 0 0 0 6 0l3-3a4 4 0 0 0-6-6l-1 1", "M14 10a4 4 0 0 0-6 0l-3 3a4 4 0 0 0 6 6l1-1")

    /** Окружность как путь: два полукруга дугами. */
    fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    /** Прямоугольник со скруглёнными углами как путь. */
    fun rect(x: Float, y: Float, w: Float, h: Float, r: Float): String =
        "M${x + r} ${y}h${w - 2 * r}a$r $r 0 0 1 $r ${r}v${h - 2 * r}a$r $r 0 0 1 ${-r} ${r}" +
            "h${-(w - 2 * r)}a$r $r 0 0 1 ${-r} ${-r}v${-(h - 2 * r)}a$r $r 0 0 1 $r ${-r}z"

    fun outline(name: String, vararg paths: String, width: Float = 2f): ImageVector {
        val builder = ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f,
        )
        paths.forEach { data ->
            builder.addPath(
                pathData = addPathNodes(data),
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
