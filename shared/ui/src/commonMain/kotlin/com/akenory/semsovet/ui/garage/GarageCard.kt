package com.akenory.semsovet.ui.garage

import com.akenory.semsovet.ui.components.MainButton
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
fun GarageCard(session: Session, family: FamilyInfo, me: String, today: String, standalone: Boolean = false, close: () -> Unit = {}) {
    var open by remember { mutableStateOf(standalone) }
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
        page = Page.LIST
        scope.launch {
            when (val result = session.garage()) {
                is Outcome.Ok -> {
                    cars = result.value.cars
                    if (open && enter) cars.singleOrNull()?.let {
                        selected = it
                        page = Page.CAR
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

    fun save(car: Car, photo: String?) {
        if (busy) return
        if (!car.valid()) {
            error = "Проверьте название, дату, пробег и доступ исполнителя"
            return
        }
        busy = true
        scope.launch {
            when (val result = session.saveCar(GarageWrite(car, photo))) {
                is Outcome.Ok -> {
                    cars = cars.filterNot { it.id == car.id } + result.value
                    selected = result.value
                    page = Page.CAR
                    error = ""
                }
                is Outcome.Failed -> error = result.message
            }
            busy = false
        }
    }

    LaunchedEffect(Unit) { refresh(enter = true) }
    if (!standalone) ElevatedCard(onClick = { open = true; if (!busy) refresh(enter = true) }, modifier = Modifier.fillMaxWidth().testTag("garage")) {
        Row(Modifier.padding(16.dp), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Illustration(cars.singleOrNull()?.let { carArt(it.name) } ?: Art.GARAGE, Modifier.size(76.dp, 54.dp))
            Column(Modifier.weight(1f)) {
                Text("Гараж", style = MaterialTheme.typography.titleLarge)
                val alerts = cars.flatMap { car -> car.alerts(today).map { car.name + " · " + it.title } }
                Text(when {
                    alerts.isNotEmpty() -> alerts.take(3).joinToString("\n")
                    cars.isNotEmpty() -> cars.joinToString(" · ") { it.name }
                    else -> "Автомобили и обслуживание"
                })
            }
        }
    }
    if (!open) return
    fun back() {
        if (busy) return
        error = ""
        when {
            page == Page.LIST -> if (standalone) close() else open = false
            page == Page.CAR || selected?.version == 0L -> { selected = null; page = Page.LIST }
            else -> page = Page.CAR
        }
    }
    Dialog(::back, DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.safeContentPadding().imePadding().padding(horizontal = 16.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = ::back, enabled = !busy) { Text(if (page == Page.LIST) "Закрыть" else "Назад") }
                    TextButton(onClick = { refresh() }, enabled = !busy) { Text("Обновить список") }
                }
                Text(page.label, style = MaterialTheme.typography.headlineSmall)
                if (error.isNotBlank()) Text(error, color = MaterialTheme.colorScheme.error)
                if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                val car = selected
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
                                        Illustration(carArt(vehicle.name), Modifier.fillMaxWidth().height(104.dp))
                                        Text(vehicle.name, style = MaterialTheme.typography.titleLarge)
                                        Text("${vehicle.km} км · Дел: ${vehicle.tasks.size} · Срочных и по сроку: ${vehicle.alerts(today).size}")
                                        Text("За год — " + rubles(vehicle.spent(today.take(4))))
                                    }
                                }
                            }
                        }
                    } else if (page == Page.LOG || page == Page.DOCS) {
                        val entries = car.entries.asReversed().filter {
                            page == Page.LOG || it.kind == ServiceKind.DOCUMENT || it.photo
                        }.sortedByDescending { it.date }
                        LazyColumn(verticalArrangement = gap) {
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
                        if (page != Page.EDIT) Text(car.name, style = MaterialTheme.typography.titleLarge)
                        when (page) {
                            Page.CAR -> {
                                Illustration(carArt(car.name), Modifier.fillMaxWidth().height(136.dp))
                                Text("${car.km} км · " + when {
                                    me == car.owner -> "Владелец"
                                    canEdit -> "Редактор"
                                    else -> "Только просмотр"
                                })
                                if (car.info.isNotEmpty()) Text(car.info)
                                car.alerts(today).forEach { Text("• " + it.title, color = MaterialTheme.colorScheme.error) }
                                if (canEdit) MainButton("Добавить запись", { task = null; page = Page.ENTRY }, Modifier.fillMaxWidth())
                                for (dest in listOf(Page.TODO, Page.LOG, Page.MONEY, Page.DOCS, Page.PDF)) {
                                    OutlinedButton(onClick = { page = dest }, modifier = Modifier.fillMaxWidth()) {
                                        Text(dest.label + if (dest == Page.TODO) " · ${car.tasks.size}" else "")
                                    }
                                }
                                if (canEdit) TextButton(onClick = { page = Page.EDIT }) { Text("Изменить автомобиль и пробег") }
                            }
                            Page.EDIT -> CarForm(car, members, me, busy) { save(it, null) }
                            Page.ENTRY -> EntryForm(car, task, today, busy, ::save)
                            Page.TASK -> TaskForm(car, members, task, source, busy) { save(it, null) }
                            Page.TODO -> Tasks(car, members, today, canEdit && !busy,
                                edit = { task = it; source = it?.source; page = Page.TASK },
                                finish = { task = it; page = Page.ENTRY },
                                save = { save(it, null) })
                            Page.MONEY -> {
                                Text("Потрачено за всё время — " + rubles(car.spent()))
                                Text("В этом году — " + rubles(car.spent(today.take(4))))
                                Text("Запланировано — " + rubles(car.planned()))
                                car.entries.filter { it.cost != null }.groupBy { it.kind }.forEach { (kind, list) ->
                                    Text(kind.label + " · " + rubles(list.sumOf { it.cost ?: 0L }))
                                }
                                car.entries.map { it.date.take(7) }.distinct().sortedDescending().forEach {
                                    Text(it + " · " + rubles(car.spent(it)))
                                }
                            }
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

@OptIn(ExperimentalResourceApi::class)
@Composable
private fun Snapshot(session: Session, car: String, entry: String) {
    var show by remember { mutableStateOf(false) }
    TextButton(onClick = { show = !show }) { Text(if (show) "Скрыть фото" else "Открыть фото") }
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
