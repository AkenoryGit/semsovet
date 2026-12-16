package com.akenory.semsovet.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.akenory.semsovet.ui.resources.Res
import com.akenory.semsovet.ui.resources.family_art
import org.jetbrains.compose.resources.imageResource
import kotlin.math.roundToInt

/** Области прозрачного листа family_art.png в пикселях. */
internal enum class Art(val x: Int, val y: Int, val w: Int, val h: Int) {
    HOUSE(24, 53, 417, 366), SHOP(451, 42, 359, 380), GIFT(858, 58, 354, 360),
    FAMILY(4, 436, 415, 382), FILES(449, 468, 359, 336), DATE(844, 452, 387, 363),
    MEAL(10, 870, 395, 341), GOLF(405, 900, 418, 277), GARAGE(832, 905, 419, 264)
}

// Пока марка и год хранятся вместе в названии. Для других поколений не показываем Golf V.
private val golfName = Regex("""(?:^|[^а-яёa-z0-9])(?:golf|гольф)[\s,./–—-]+(?:v|5|2006)(?:$|[^а-яёa-z0-9])""")
internal fun carArt(name: String) = if (golfName.containsMatchIn(name.lowercase())) Art.GOLF else Art.GARAGE

/** Подпись и действие задаёт родительская карточка. */
@Composable
internal fun Illustration(art: Art, modifier: Modifier) {
    val sheet = imageResource(Res.drawable.family_art)
    Canvas(modifier) {
        val scale = minOf(size.width / art.w, size.height / art.h)
        val width = (scale * art.w).roundToInt()
        val height = (scale * art.h).roundToInt()
        if (width > 0 && height > 0) drawImage(
            sheet, srcOffset = IntOffset(art.x, art.y), srcSize = IntSize(art.w, art.h),
            dstOffset = IntOffset(((size.width - width) / 2).roundToInt(), ((size.height - height) / 2).roundToInt()),
            dstSize = IntSize(width, height), filterQuality = FilterQuality.High,
        )
    }
}
