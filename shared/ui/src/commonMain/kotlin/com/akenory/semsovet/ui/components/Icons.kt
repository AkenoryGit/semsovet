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
    val Heart = outline("Люблю", "M12 20s-7-4.5-7-10a4 4 0 0 1 7-2.6A4 4 0 0 1 19 10c0 5.5-7 10-7 10z")
    val Ban = outline("Не дарить", circle(12f, 12f, 8f), "M6.5 6.5l11 11")
    val Ruler = outline("Размеры", rect(3f, 8f, 18f, 8f, 1.5f), "M7 8v3M11 8v4M15 8v3")
    val Pencil = outline("Изменить", "M4 20h4l10-10-4-4L4 16v4z", "M13 7l4 4")
    val Calendar = outline("Даты", rect(4f, 5f, 16f, 15f, 2f), "M4 10h16", "M8 3v4M16 3v4")
    val Gift = outline("Подарок", rect(5f, 11f, 14f, 9f, 1.5f), rect(3f, 7f, 18f, 4f, 1f), "M12 7v13", "M12 7c-1.5-3.5-5.5-3-4.5 0M12 7c1.5-3.5 5.5-3 4.5 0")
    val Star = outline("Праздник", "M12 4l2.4 5 5.6.6-4.2 3.8 1.2 5.6-5-2.7-5 2.7 1.2-5.6L4 9.6l5.6-.6z")
    val Grip = outline(
        "Перетащить",
        circle(9f, 6f, 0.6f), circle(15f, 6f, 0.6f), circle(9f, 12f, 0.6f), circle(15f, 12f, 0.6f), circle(9f, 18f, 0.6f), circle(15f, 18f, 0.6f),
        width = 2.4f,
    )
    val Plus = outline("Добавить", "M12 5v14M5 12h14")
    val Camera = outline("Снять", rect(3f, 7f, 18f, 13f, 2f), "M8 7l1.5-3h5L16 7", circle(12f, 13.5f, 3.5f))
    val Image = outline("Из галереи", rect(3f, 4f, 18f, 16f, 2f), circle(9f, 9.5f, 1.5f), "M21 16l-5-5-8 8")
    val Close = outline("Закрыть", "M6 6l12 12M18 6L6 18")
    // Покупки (шаг 3.1а): значки списков и шторки товара — из макетов 0.6 (`make_06.py`).
    val Leaf = outline("Дача", "M5 19c0-8 5-13 14-14-1 9-6 14-14 14zM5 19l7-7")
    val Suitcase = outline("Поездка", rect(4f, 7.5f, 16f, 12f, 2f), "M9 7.5V5h6v2.5M4 12.5h16")
    val Cross = outline("Аптека", "M9.5 4h5v5.5H20v5h-5.5V20h-5v-5.5H4v-5h5.5z")
    val Bag = outline("Иду в магазин", "M5 8h14l-1 12H6z", "M9 10V7a3 3 0 0 1 6 0v3")
    val Minus = outline("Меньше", "M5 12h14")
    val Trash = outline("Удалить", "M5 7h14M10 7V4.5h4V7M6.5 7l1 13h9l1-13")
    val CloudOff = outline("Нет связи", "M3 3l18 18", "M7 18h10.5M20.3 15.6A4 4 0 0 0 17 9.5a6 6 0 0 0-8.6-3.4M5.6 8.4A4.5 4.5 0 0 0 7 18")
    val Bell = outline("Напоминания", "M6 16V11a6 6 0 0 1 12 0v5l2 2H4z", "M10 20a2 2 0 0 0 4 0")
    val Check = outline("Отмечено", "M5 12.5l4.5 4.5L19 7.5")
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
