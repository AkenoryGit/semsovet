package com.akenory.semsovet.ui.garage

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.Car
import com.akenory.semsovet.ui.resources.*
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.imageResource

internal enum class Body(val label: String, val sprite: DrawableResource) {
    SEDAN("Седан", Res.drawable.vehicle_sedan),
    HATCH("Хэтчбек", Res.drawable.vehicle_hatch),
    WAGON("Универсал", Res.drawable.vehicle_wagon),
    LIFTBACK("Лифтбек", Res.drawable.vehicle_liftback),
    COUPE("Купе", Res.drawable.vehicle_coupe),
    CABRIO("Кабриолет", Res.drawable.vehicle_cabrio),
    SUV("Внедорожник", Res.drawable.vehicle_suv),
    CROSS("Кроссовер", Res.drawable.vehicle_cross),
    MPV("Минивэн", Res.drawable.vehicle_mpv),
    PICKUP("Пикап", Res.drawable.vehicle_pickup),
    VAN("Фургон", Res.drawable.vehicle_van),
    BUS("Микроавтобус", Res.drawable.vehicle_bus),
}

internal val catalogue = mapOf(
    "Volkswagen" to mapOf("Golf" to Body.HATCH, "Polo" to Body.SEDAN, "Tiguan" to Body.CROSS, "Passat" to Body.SEDAN, "Transporter" to Body.BUS),
    "Toyota" to mapOf("Camry" to Body.SEDAN, "Corolla" to Body.SEDAN, "RAV4" to Body.CROSS, "Land Cruiser" to Body.SUV, "Hilux" to Body.PICKUP),
    "Lada" to mapOf("Vesta" to Body.SEDAN, "Granta" to Body.LIFTBACK, "Largus" to Body.WAGON, "Niva" to Body.SUV),
    "Kia" to mapOf("Rio" to Body.SEDAN, "Ceed" to Body.HATCH, "Sportage" to Body.CROSS),
    "Hyundai" to mapOf("Solaris" to Body.SEDAN, "Creta" to Body.CROSS),
    "Renault" to mapOf("Logan" to Body.SEDAN, "Duster" to Body.CROSS),
    "Škoda" to mapOf("Octavia" to Body.LIFTBACK, "Rapid" to Body.LIFTBACK),
    "Ford" to mapOf("Focus" to Body.HATCH, "Transit" to Body.VAN),
)

internal const val DEFAULT_PAINT = 0xabb1b6

internal fun modelsFor(make: String) = catalogue.entries
    .firstOrNull { it.key.equals(make.trim(), ignoreCase = true) }?.value.orEmpty()

internal fun suggestedBody(make: String, model: String) = modelsFor(make).entries
    .firstOrNull { it.key.equals(model.trim(), ignoreCase = true) }?.value

internal fun vehicleName(make: String, model: String, year: String) =
    if (make.isBlank() && model.isBlank()) ""
    else listOf(make, model, year).filter { it.isNotBlank() }.joinToString(" ")

// Только точная пара из старого каталога. Не обрезаем произвольные названия моделей.
internal val Car.catalogueModel: String
    get() = if (make == "Volkswagen" && model == "Golf V") "Golf" else model

// В старых карточках автоматически составленное имя хранится как обычная строка.
internal val Car.hasGeneratedName: Boolean
    get() = name.isNotBlank() && name == vehicleName(make, model, year?.toString().orEmpty())

internal val Car.displayName: String
    get() = if (catalogueModel != model && hasGeneratedName)
        vehicleName(make, catalogueModel, year?.toString().orEmpty()) else name

internal fun Car.shape(): Body = Body.entries.find { it.name == body }
    ?: suggestedBody(make, catalogueModel)
    ?: Body.SEDAN

// Каналы текстуры из PackVehicles: R — свет и нейтральные детали,
// G — вклад краски, B — фонари. Прозрачность и геометрия всегда одинаковы.
private fun paintFilter(color: Color) = ColorFilter.colorMatrix(
    ColorMatrix(floatArrayOf(
        1f, color.red,   1f, 0f, 0f,
        1f, color.green, 0f, 0f, 0f,
        1f, color.blue,  0f, 0f, 0f,
        0f, 0f,          0f, 1f, 0f,
    ))
)

@Composable
internal fun VehicleArt(car: Car, modifier: Modifier) {
    val type = car.shape()
    VehicleImage(type.sprite, car.paint, modifier, type.label)
}

@Composable
private fun VehicleImage(sprite: DrawableResource, rgb: Int?, modifier: Modifier, description: String?) {
    val paint by animateColorAsState(Color(0xff000000.toInt() or (rgb ?: DEFAULT_PAINT)))
    Image(
        bitmap = imageResource(sprite),
        contentDescription = description,
        modifier = modifier,
        colorFilter = remember(paint) { paintFilter(paint) },
        filterQuality = FilterQuality.High,
    )
}

@Composable
internal fun BodyPicker(car: Car, select: (Body) -> Unit) {
    val selected = car.shape()
    val colors = SemsovetTheme.colors
    val state = rememberLazyListState(initialFirstVisibleItemIndex = selected.ordinal)
    LaunchedEffect(car.make, car.model, selected) {
        val layout = state.layoutInfo
        val visible = layout.visibleItemsInfo.any {
            it.index == selected.ordinal && it.offset >= 0 && it.offset + it.size <= layout.viewportEndOffset
        }
        if (!visible) state.scrollToItem(selected.ordinal)
    }
    Text("Кузов · ${selected.label}", style = SemsovetTheme.type.titleMedium, color = colors.ink)
    LazyRow(Modifier.fillMaxWidth().selectableGroup(), state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(Body.entries, key = { it.name }) { type ->
            val active = type == selected
            Column(
                Modifier.widthIn(min = 124.dp).clip(Corners.action)
                    .background(if (active) colors.blush else colors.tile)
                    .border(if (active) 2.dp else 1.dp, if (active) colors.kumach else colors.line, Corners.action)
                    .selectable(active, role = Role.RadioButton) { select(type) }
                    .padding(10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                VehicleImage(type.sprite, car.paint, Modifier.size(104.dp, 66.dp), description = null)
                Text(type.label, style = SemsovetTheme.type.labelLarge, color = colors.ink)
            }
        }
    }
}
