package com.akenory.semsovet.ui.shell

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.layout.Tab

/**
 * Значки вкладок — те же контуры, что в макетах (docs/design/canvas/mock.py, IC): сетка 24, линия 1,9,
 * скруглённые концы. Цвет задаёт Icon(tint), поэтому линия здесь просто чёрная.
 */
internal object TabIcons {
    val Home = outline("Главная", "M4 11l8-6.5 8 6.5M6 9.5V20h12V9.5")

    val Shop = outline(
        "Покупки",
        "M3 4h2l2.4 11h10.2L20 8H6.2",
        circle(9f, 19f, 1.4f),
        circle(17f, 19f, 1.4f),
    )

    val Gifts = outline(
        "Подарки",
        "M4.5 8h15a1 1 0 0 1 1 1v2a1 1 0 0 1 -1 1h-15a1 1 0 0 1 -1 -1v-2a1 1 0 0 1 1 -1z",
        "M5 12v8h14v-8M12 8v12M12 8c-1.5-3-5-3.5-5-1.2C7 8 9.5 8 12 8zm0 0c1.5-3 5-3.5 5-1.2C17 8 14.5 8 12 8z",
    )

    val Menu = outline(
        "Меню",
        "M7 3v8M5 3v5a2 2 0 0 0 4 0V3M7 11v10M16 3c-2 1.5-2.5 4-2.5 7H17V3zM17 10v11",
    )

    val More = outline("Ещё", circle(5.5f, 12f, 1.3f), circle(12f, 12f, 1.3f), circle(18.5f, 12f, 1.3f))

    fun of(tab: Tab): ImageVector = when (tab) {
        Tab.HOME -> Home
        Tab.SHOP -> Shop
        Tab.GIFTS -> Gifts
        Tab.MENU -> Menu
        Tab.GARAGE -> outline("Гараж", "M3 19V9l9-6 9 6v10M6 19V10h12v9M6 14h12M6 18h12")
        Tab.MORE -> More
    }

    /** Окружность как путь: два полукруга дугами. */
    private fun circle(cx: Float, cy: Float, r: Float): String =
        "M${cx - r} ${cy}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    private fun outline(name: String, vararg paths: String): ImageVector {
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
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return builder.build()
    }
}
