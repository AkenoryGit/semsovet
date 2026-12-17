package com.akenory.semsovet.ui.garage

import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.theme.SemsovetTheme
import androidx.compose.ui.Alignment
import com.akenory.semsovet.ui.components.Art
import com.akenory.semsovet.ui.components.Illustration
import com.akenory.semsovet.ui.components.carArt
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.LocalPhone
import kotlinx.coroutines.launch
import kotlin.io.encoding.Base64
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.decodeToImageBitmap

private enum class Page(val label: String) {
    LIST("Гараж"), CAR("Автомобиль"), LOG("История"), TODO("Нужно сделать"), DOCS("Документы"),
    MONEY("Расходы"), EDIT("Карточка"), ENTRY("Запись"), TASK("Дело"), PDF("Сервисная книжка")
}

@Composable
fun GarageCard(session: Session, family: FamilyInfo, me: String, today: String, target: Pair<String, String>? = null, close: () -> Unit = {}) {
    var focus by remember { mutableStateOf(target) }
    var cars by remember { mutableStateOf(emptyList<Car>()) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var selected by remember { mutableStateOf<Car?>(null) }
    var page by remember { mutableStateOf(Page.LIST) }
    var source by remember { mutableStateOf<String?>(null) }
    var task by remember { mutableStateOf<GarageTask?>(null) }
    val scope = rememberCoroutineScope()
    val members = family.members.filterNot { it.left }
    val phone = LocalPhone.current

    fun refresh(enter: Boolean = false) {
        busy = true
        error = ""
        selected = null
        cars = emptyList()
        page = Page.LIST
        scope.launch {
            when (val result = session.garage()) {
                is Outcome.Ok -> {
                    cars = result.value.cars
                    if (enter) {
                        val pick = focus
                        selected = if (pick == null) cars.singleOrNull() else cars.find { c ->
                            c.id == pick.first && c.alerts(today).any { it.id == pick.second }
                        }
                        if (selected != null) page = if (pick == null) Page.CAR else Page.TODO
                    }
                }
                is Outcome.Failed -> {
                    cars = emptyList()
                    error = result.message
                }
            }
            busy = false
        }
    }

    fun save(car: Car, photo: String?, cover: String? = null, extras: List<String> = emptyList()) {
        if (busy) return
        if (!car.valid()) {
            error = "Проверьте название, дату, пробег и доступ исполнителя"
            return
        }
        busy = true
        scope.launch {
            when (val result = session.saveCar(GarageWrite(car, photo, extras, cover, selected?.cover == true && !car.cover, extended = true))) {
                is Outcome.Ok -> {
                    cars = cars.filterNot { it.id == car.id } + result.value
                    selected = result.value
                    if (page != Page.TODO) page = Page.CAR
                    focus = null
                    error = ""
                }
                is Outcome.Failed -> error = result.message
            }
            busy = false
        }
    }

    LaunchedEffect(family.id, me) { refresh(enter = true) }
    // Отзыв доступа на другом телефоне не должен оставлять открытым старый снимок.
    LaunchedEffect(family.id, me, busy, family.version) {
        if (busy) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(60_000)
            val fresh = (session.garage() as? Outcome.Ok)?.value?.cars.orEmpty()
            cars = fresh
            val previous = selected ?: continue
            if (previous.version == 0L) continue
            val current = fresh.find { it.id == previous.id }
            if (current == null || previous.edits(me) && !current.edits(me)) {
                selected = null
                page = Page.LIST
                error = "Не удалось подтвердить доступ. Обновите список."
            } else if (page !in listOf(Page.ENTRY, Page.TASK, Page.EDIT)) selected = current
        }
    }
    fun back() {
        if (busy) return
        error = ""
        focus = null
        when {
            page == Page.LIST -> close()
            page == Page.CAR || selected?.version == 0L -> { selected = null; page = Page.LIST }
            else -> page = Page.CAR
        }
    }
    val wide = com.akenory.semsovet.ui.shell.LocalWide.current
    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.widthIn(max = if (wide) 1024.dp else 560.dp).testTag("preview-car").safeContentPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::back, enabled = !busy) { Text(if (page == Page.LIST) "Закрыть" else "Назад") }
                    TextButton(onClick = { refresh() }, enabled = !busy) { Text("Обновить список") }
                }
                if (page != Page.CAR) Text(page.label, Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val car = selected
                Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    if (wide && car != null) {
                        LazyColumn(Modifier.width(232.dp).testTag("garage-side"), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(cars.sortedBy { it.name }, key = { it.id }) { vehicle ->
                                OutlinedCard(
                                    onClick = { selected = vehicle; focus = null; page = Page.CAR; error = "" },
                                    enabled = !busy && page !in listOf(Page.ENTRY, Page.TASK, Page.EDIT),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        VehicleArt(vehicle, Modifier.fillMaxWidth().height(80.dp))
                                        Text(vehicle.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${vehicle.km} км")
                                    }
                                }
                            }
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        key(page, car?.id) {
                            val gap = Arrangement.spacedBy(10.dp)
                            if (car == null) {
                                LazyColumn(verticalArrangement = gap) {
                                    item {
                                        MainButton("Добавить автомобиль", modifier = Modifier.fillMaxWidth(), busy = busy, onClick = {
                                            selected = Car(Ids.newId(), me, "")
                                            page = Page.EDIT
                                        })
                                    }
                                    items(cars.sortedBy { it.name }, key = { it.id }) { vehicle ->
                                        OutlinedCard(onClick = { selected = vehicle; page = Page.CAR }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(16.dp)) {
                                                if (vehicle.cover) key(vehicle.version) { Snapshot(session, vehicle.id, "_cover") } else VehicleArt(vehicle, Modifier.fillMaxWidth().height(104.dp))
                                                Text(vehicle.name, style = MaterialTheme.typography.titleLarge)
                                                Text("${vehicle.km} км · Дел: ${vehicle.tasks.size} · Срочных и по сроку: ${vehicle.alerts(today).size}")
                                                Text("За год — " + rubles(vehicle.spent(today.take(4))))
                                            }
                                        }
                                    }
                                }
                            } else if (page == Page.LOG || page == Page.DOCS) {
                                var filter by remember { mutableStateOf<ServiceKind?>(null) }
                                var month by remember { mutableStateOf<String?>(null) }
                                val entries = car.entries.asReversed().filter {
                                    (page == Page.LOG || it.kind == ServiceKind.DOCUMENT || it.photo) &&
                                        (filter == null || it.kind == filter) && it.date.startsWith(month.orEmpty())
                                }.sortedByDescending { it.date }
                                LazyColumn(verticalArrangement = gap) {
                                    item {
                                        Choices(listOf(null) + ServiceKind.entries, filter, { it?.label ?: "Все работы" }) { filter = it }
                                        Choices(listOf(null) + car.entries.map { it.date.take(7) }.distinct().sortedDescending(),
                                            month, { it ?: "Все месяцы" }) { month = it }
                                        Text("По выборке · " + rubles(entries.sumOf { it.cost ?: 0L }))
                                        TextButton({ page = Page.PDF }) { Text("Вся история в PDF") }
                                    }
                                    if (entries.isEmpty()) item { Text("Пока нет записей") }
                                    items(entries, key = { it.id }) { entry ->
                                        OutlinedCard(Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(12.dp)) {
                                                Text(entry.date + " · " + entry.kind.label + (entry.km?.let { " · $it км" } ?: ""))
                                                Text(entry.title, style = MaterialTheme.typography.titleMedium)
                                                if (entry.details.isNotEmpty()) Text(entry.details)
                                                entry.cost?.let { Text(rubles(it)) }
                                                members.find { it.id == entry.author }?.let { Text(it.name) }
                                                car.entries.find { it.id == entry.source }?.let { Text("По записи «${it.title}»") }
                                                if (entry.photo) Snapshot(session, car.id, entry.id)
                                                repeat(entry.extraPhotos) { Snapshot(session, car.id, entry.id + "_" + it) }
                                                if (car.edits(me)) TextButton(onClick = {
                                                    source = entry.id
                                                    task = null
                                                    page = Page.TASK
                                                }) { Text("Запланировать по записи") }
                                            }
                                        }
                                    }
                                }
                            } else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp), verticalArrangement = gap) {
                                val canEdit = car.edits(me)
                                if (page != Page.EDIT && page != Page.CAR) Text(car.name, style = MaterialTheme.typography.titleLarge)
                                when (page) {
                                    Page.CAR -> {
                                        if (car.cover) key(car.version) { Snapshot(session, car.id, "_cover") } else VehicleArt(car, Modifier.fillMaxWidth().height(136.dp))
                                        Text(car.name, style = MaterialTheme.typography.headlineSmall)
                                        val details = listOfNotNull(car.make, car.model, car.year?.toString(), car.shape().label,
                                            car.plate, car.vin, car.engine).filter { it.isNotBlank() && !car.name.contains(it) }
                                        if (details.isNotEmpty()) Text(details.joinToString(" · "), color = SemsovetTheme.colors.inkMuted)
                                        val role = when {
                                            me == car.owner -> "Владелец"
                                            canEdit -> "Редактор"
                                            else -> "Только просмотр"
                                        }
                                        val access = when {
                                            car.everyone -> "Вся семья"
                                            car.readers.isEmpty() && car.editors.isEmpty() -> "Только я"
                                            else -> "Выбранные участники"
                                        }
                                        Text("$role · $access", color = SemsovetTheme.colors.pineText)
                                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            for ((label, value) in listOf("Пробег" to "${car.km} км", "За год" to rubles(car.spent(today.take(4))))) {
                                                Card(Modifier.weight(1f)) {
                                                    Column(Modifier.padding(12.dp)) {
                                                        Text(value, style = MaterialTheme.typography.titleMedium)
                                                        Text(label, color = SemsovetTheme.colors.inkMuted)
                                                    }
                                                }
                                            }
                                        }
                                        val service = car.tasks.filter { it.everyKm != null || it.everyMonths != null || it.title.startsWith("ТО") }
                                        val alerts = car.alerts(today)
                                        Surface(onClick = { page = Page.TODO }, shape = MaterialTheme.shapes.large,
                                            color = if (alerts.isEmpty()) SemsovetTheme.colors.pineSoft else SemsovetTheme.colors.goldSoft,
                                            modifier = Modifier.fillMaxWidth()) {
                                            Column(Modifier.padding(14.dp)) {
                                                Text(when {
                                                    service.isEmpty() -> "ТО не запланировано"
                                                    service.any { it.reached(today, car.km) } -> "Пора на ТО"
                                                    else -> "ТО · " + service.joinToString { listOfNotNull(it.due, it.atKm?.let { km -> "через ${km - car.km} км" }).joinToString(" / ").ifEmpty { it.title } }
                                                }, color = SemsovetTheme.colors.ink)
                                                alerts.take(3).forEach { Text("• " + it.title, color = SemsovetTheme.colors.ink) }
                                            }
                                        }
                                        if (car.info.isNotEmpty()) Text(car.info)
                                        val actions = listOf(Page.TODO to Icons.Check, Page.LOG to Icons.Calendar,
                                            Page.MONEY to Icons.Suitcase, Page.DOCS to Icons.Image)
                                        actions.chunked(2).forEach { pair ->
                                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                                pair.forEach { (dest, icon) ->
                                                    Card(onClick = { page = dest }, modifier = Modifier.weight(1f).fillMaxHeight()) {
                                                        Row(Modifier.padding(12.dp).heightIn(min = 28.dp), verticalAlignment = Alignment.CenterVertically) {
                                                            Icon(icon, null, tint = SemsovetTheme.colors.pineText)
                                                            Text(dest.label + if (dest == Page.TODO) " · ${car.tasks.size}" else "",
                                                                Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelLarge)
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                        if (canEdit) MainButton("Добавить запись", { task = null; page = Page.ENTRY }, Modifier.fillMaxWidth())
                                        TextButton({ page = Page.PDF }) { Text("Сервисная книжка · PDF") }
                                        if (canEdit) TextButton(onClick = { page = Page.EDIT }) { Text("Изменить автомобиль и пробег") }
                                    }
                                    Page.EDIT -> CarForm(car, members, me, busy) { updated, image -> save(updated, null, image) }
                                    Page.ENTRY -> EntryForm(car, task, today, busy) { updated, images ->
                                        save(updated, images.firstOrNull(), extras = images.drop(1))
                                    }
                                    Page.TASK -> TaskForm(car, members, task, source, busy) { save(it, null) }
                                    Page.TODO -> Tasks(car, members, today, canEdit && !busy, focus?.second,
                                        edit = { task = it; source = it?.source; page = Page.TASK },
                                        finish = { task = it; page = Page.ENTRY },
                                        save = { save(it, null) })
                                    Page.MONEY -> Expenses(car, today)
                                    Page.PDF -> {
                                        var costs by remember { mutableStateOf(false) }
                                        var notes by remember { mutableStateOf(false) }
                                        Text("В отчёте будут даты, виды работ и пробег. Проверьте текст перед отправкой.")
                                        Toggle("Показывать стоимость", costs) { costs = it }
                                        Toggle("Включить название авто, заголовки и заметки", notes) { notes = it }
                                        MainButton("Поделиться PDF", modifier = Modifier.fillMaxWidth(), busy = busy, onClick = {
                                            busy = true
                                            scope.launch {
                                                when (val result = session.garagePdf(car.id, costs, notes)) {
                                                    is Outcome.Ok -> if (!runCatching { phone.sharePdf(Base64.decode(result.value.data)) }.getOrDefault(false))
                                                        error = "Не удалось открыть PDF"
                                                    is Outcome.Failed -> error = result.message
                                                }
                                                busy = false
                                            }
                                        })
                                    }
                                    else -> Unit
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun Snapshot(session: Session, car: String, entry: String) {
    var show by remember(entry) { mutableStateOf(entry == "_cover") }
    if (entry != "_cover") TextButton(onClick = { show = !show }) { Text(if (show) "Скрыть фото" else "Открыть фото") }
    if (show) {
        var bitmap by remember { mutableStateOf<androidx.compose.ui.graphics.ImageBitmap?>(null) }
        var status by remember { mutableStateOf("Загрузка…") }
        LaunchedEffect(Unit) {
            when (val result = session.garagePhoto(car, entry)) {
                is Outcome.Failed -> status = result.message
                is Outcome.Ok -> {
                    bitmap = runCatching { Base64.decode(result.value.data).decodeToImageBitmap() }.getOrNull()
                    status = "Не удалось открыть фото"
                }
            }
        }
        bitmap?.let { Image(it, "Снимок", Modifier.fillMaxWidth().heightIn(max = 480.dp)) } ?: Text(status)
    }
}
