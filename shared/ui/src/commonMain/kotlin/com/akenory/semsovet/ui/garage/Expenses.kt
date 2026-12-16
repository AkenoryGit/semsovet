package com.akenory.semsovet.ui.garage

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.wire.*
import kotlin.math.min

private val colors = listOf(0xFFBD3C35, 0xFFE6A532, 0xFF53856D, 0xFF4F81AD,
    0xFF985392, 0xFF417F80, 0xFF9D6550, 0xFF80858F).map { Color(it) }
private val months = "Янв Фев Мар Апр Май Июн Июл Авг Сен Окт Ноя Дек".split(" ")

@Composable
internal fun Expenses(car: Car, today: String) {
    var year by remember { mutableIntStateOf(today.take(4).toInt()) }
    val prefix = year.toString().padStart(4, '0')
    val total = car.spent(prefix)
    val groups = car.entries.filter { it.date.startsWith(prefix) && (it.cost ?: 0) > 0 }
        .groupBy { it.kind }.mapValues { (_, rows) -> rows.sumOf { it.cost ?: 0L } }.toList().sortedByDescending { it.second }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        TextButton({ year-- }, enabled = year > 0) { Text("‹ Назад") }
        Text(prefix, style = MaterialTheme.typography.titleLarge)
        TextButton({ year++ }, enabled = year < 9999) { Text("Далее ›") }
    }
    val years = (car.entries.map { it.date.take(4) } + today.take(4)).distinct().sortedDescending()
    Choices(years, prefix, { it }) { year = it.toInt() }
    Text(rubles(total), style = MaterialTheme.typography.headlineMedium)
    if (total == 0L) Text("За этот год расходов нет") else {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(184.dp)) {
                val stroke = 29.dp.toPx()
                var angle = -90f
                groups.forEach { (kind, amount) ->
                    val sweep = (360.0 * amount / total).toFloat()
                    drawArc(colors[kind.ordinal], angle, sweep, false, Offset(stroke/2, stroke/2),
                        Size(size.width-stroke, size.height-stroke), style = Stroke(stroke))
                    angle += sweep
                }
            }
            VehicleArt(car, Modifier.size(104.dp, 80.dp))
        }
        groups.forEach { (kind, amount) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(colors[kind.ordinal], CircleShape))
                Text(kind.label, Modifier.weight(1f).padding(start = 8.dp))
                Text(rubles(amount))
            }
        }
        Text("По месяцам", style = MaterialTheme.typography.titleMedium)
        val amounts = (1..12).map { car.spent(prefix + "-" + it.toString().padStart(2, '0')) }
        val peak = amounts.max().toFloat()
        amounts.forEachIndexed { index, amount ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(months[index], Modifier.widthIn(min = 48.dp))
                Box(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                    Box(Modifier.fillMaxWidth(min(1f, amount / peak)).height(12.dp)
                        .background(MaterialTheme.colorScheme.primary, CircleShape))
                }
                Text(rubles(amount))
            }
        }
    }
    HorizontalDivider()
    Text("План по всем открытым делам · " + rubles(car.planned()))
    Text("Потрачено за всё время · " + rubles(car.spent()))
}
