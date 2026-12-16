package com.akenory.semsovet.ui.garage

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import com.akenory.semsovet.ui.components.*
import com.akenory.semsovet.core.wire.Car

internal enum class Body(val label: String, val roof: Float, val rear: Float, val end: Float, val lift: Float = 0f) {
    SEDAN("Седан", 40f, 222f, 316f),
    HATCH("Хэтчбек", 33f, 238f, 283f),
    WAGON("Универсал", 35f, 279f, 326f),
    LIFTBACK("Лифтбек", 40f, 213f, 325f),
    COUPE("Купе", 50f, 205f, 306f),
    CABRIO("Кабриолет", 48f, 150f, 305f),
    SUV("Внедорожник", 17f, 269f, 299f, 12f),
    CROSS("Кроссовер", 26f, 245f, 302f, 8f),
    MPV("Минивэн", 20f, 269f, 315f),
    PICKUP("Пикап", 26f, 207f, 339f, 10f),
    VAN("Фургон", 9f, 304f, 318f),
    BUS("Микроавтобус", 9f, 310f, 328f),
    GOLF("Golf V · 5 дверей", 32f, 241f, 288f)
}

internal val catalogue = mapOf(
    "Volkswagen" to mapOf("Golf V" to Body.GOLF, "Polo" to Body.SEDAN, "Tiguan" to Body.CROSS, "Passat" to Body.SEDAN, "Transporter" to Body.BUS),
    "Toyota" to mapOf("Camry" to Body.SEDAN, "Corolla" to Body.SEDAN, "RAV4" to Body.CROSS, "Land Cruiser" to Body.SUV, "Hilux" to Body.PICKUP),
    "Lada" to mapOf("Vesta" to Body.SEDAN, "Granta" to Body.LIFTBACK, "Largus" to Body.WAGON, "Niva" to Body.SUV),
    "Kia" to mapOf("Rio" to Body.SEDAN, "Ceed" to Body.HATCH, "Sportage" to Body.CROSS),
    "Hyundai" to mapOf("Solaris" to Body.SEDAN, "Creta" to Body.CROSS),
    "Renault" to mapOf("Logan" to Body.SEDAN, "Duster" to Body.CROSS),
    "Škoda" to mapOf("Octavia" to Body.LIFTBACK, "Rapid" to Body.LIFTBACK),
    "Ford" to mapOf("Focus" to Body.HATCH, "Transit" to Body.VAN),
)
internal fun Car.shape() = Body.entries.find { it.name == body }
    ?: if (carArt(name) == Art.GOLF) Body.GOLF else catalogue[make]?.get(model) ?: Body.SEDAN

@Composable
internal fun VehicleArt(car: Car, modifier: Modifier) {
    val type = car.shape()
    val paint by animateColorAsState(Color(0xff000000.toInt() or (car.paint ?: 0x173660)))
    if (type == Body.GOLF && (car.paint ?: 0x173660) == 0x173660) {
        Illustration(Art.GOLF, modifier)
        return
    }
    Canvas(modifier.semantics { contentDescription = type.label }) {
        val scale = minOf(size.width / 360, size.height / 184)
        val ink = Color(0xff202936)
        val chrome = Color(0xffc7d3de)
        val glass = Brush.verticalGradient(listOf(Color(0xff9aafbe), ink), 20f, 97f)
        val coat = Brush.verticalGradient(listOf(lerp(paint, Color.White, .38f), paint, lerp(paint, Color.Black, .45f)), 24f, 149f)
        val end = type.end
        val top = type.roof
        val rear = type.rear
        val low = 145f - type.lift
        val van = type == Body.VAN || type == Body.BUS
        val cab = type == Body.CABRIO
        val tail = when (type) {
            Body.PICKUP, Body.VAN -> rear + 3
            Body.SEDAN, Body.COUPE -> end - 45
            else -> end - 8
        }
        fun polygon(vararg xy: Float) = Path().apply {
            moveTo(xy[0], xy[1])
            for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i+1])
            close()
        }
        withTransform({
            translate((size.width - end * scale) / 2, (size.height - 184 * scale) / 2)
            scale(scale, scale, Offset.Zero)
        }) {
            drawOval(Color.Black.copy(.14f), Offset(12f, 130f), Size(end - 8, 41f))
            drawCircle(ink, 23f, Offset(50f, 140f))
            val pillar = if (van) 111f else 153f
            val base = if (van) 45f else 84f
            drawPath(polygon(12f,107f,base,87f,pillar-56,top+7,pillar,top,rear,top,
                tail,76f,end,80f,end,low-20,110f,low+7,15f,low), coat)
            drawPath(polygon(base,87f,pillar-55,top+11,pillar-6,top+6,pillar-39,90f),glass)
            if (!cab) {
                val window = if (type == Body.VAN) 172f else tail-4
                drawPath(polygon(pillar-31,90f,pillar,top+6,minOf(window,rear-4),top+5,window,75f),glass)
                drawLine(ink,Offset(pillar+35,top+4),Offset(pillar+28,85f),6f)
            }
            drawPath(polygon(12f,107f,base,87f,pillar-39,90f,108f,113f),lerp(paint,Color.White,.24f))
            drawPath(polygon(12f,107f,108f,113f,110f,low+7,15f,low),coat)
            drawLine(Color.White.copy(.55f),Offset(111f,113f),Offset(end,91f),2f)
            drawPath(polygon(37f,115f,81f,117f,76f,132f,41f,130f),ink)
            for (x in listOf(16f,82f)) drawRoundRect(Color(0xfffff5cd),Offset(x,if (x<20) 112f else 116f),Size(21f,9f),CornerRadius(4f))
            drawRoundRect(Color(0xffde362f),Offset(end-15,84f),Size(15f,11f),CornerRadius(3f))
            for (x in listOf(141f,end-42)) {
                val center = Offset(x,if (x<150) 145f else 125f)
                drawCircle(ink,27f,center)
                drawCircle(chrome,17f,center)
                drawCircle(Color.Gray,12f,center)
                repeat(5) { rotate(it*72f,center) { drawLine(chrome,center,center+Offset(0f,14f),4f) } }
            }
            for (x in if (cab || type == Body.COUPE || van) listOf(175f) else listOf(175f,220f))
                drawLine(chrome,Offset(x,94f),Offset(x+10,93f),3f)
        }
    }
}
