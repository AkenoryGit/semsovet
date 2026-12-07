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
internal object Icons {
    val Back = outline("Назад", "M15 5l-7 7 7 7")
    val Chevron = outline("Открыть", "M9 5l7 7-7 7")
    val Mail = outline("Почта", rect(3f, 5f, 18f, 14f, 2f), "M3.5 6.5l8.5 6.5 8.5-6.5")
    val Phone = outline("Телефон", rect(7f, 3f, 10f, 18f, 2.5f), "M11 18h2")
    val User = outline("Человек", circle(12f, 8f, 3.5f), "M5 20a7 7 0 0 1 14 0")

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
