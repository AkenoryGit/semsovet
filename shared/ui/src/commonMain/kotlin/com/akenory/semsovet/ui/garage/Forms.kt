package com.akenory.semsovet.ui.garage

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.decodeToImageBitmap
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.FormField as Field
import com.akenory.semsovet.ui.components.Chip
import kotlinx.datetime.LocalDate
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.ui.components.LocalPhone
import kotlin.io.encoding.Base64

@Composable
internal fun Toggle(label: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(on, role = Role.Checkbox, onValueChange = change),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Checkbox(on, null)
        Text(label)
    }
}

private fun dateError(value: String?) = if (value == null || (value.length == 10 &&
    runCatching { LocalDate.parse(value).toString() == value }.getOrDefault(false))) null else "Введите дату, например 2026-03-15"

private fun kmError(value: String) = if (value.isBlank() || value.toIntOrNull() in 0..99999999) null else "Укажите целое число километров"

private fun amountError(value: String) = if (value.isBlank() || parseKopecks(value) != null) null else "Введите сумму, например 1250,50"

@Composable
internal fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, choose: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            Chip(label(option), selected == option, { choose(option) })
        }
    }
}

private fun vehicleName(make: String, model: String, year: String) =
    if (make.isBlank() && model.isBlank()) ""
    else listOf(make, model, year).filter { it.isNotBlank() }.joinToString(" ")

private fun modelKey(make: String, model: String) = make.trim().lowercase() to model.trim().lowercase()

@OptIn(org.jetbrains.compose.resources.ExperimentalResourceApi::class)
@Composable
internal fun CarForm(car: Car, members: List<MemberInfo>, me: String, busy: Boolean, save: (Car, String?) -> Unit) {
    val active = members.map { it.id }.toSet()
    var draft by remember { mutableStateOf(car.copy(readers = car.readers.intersect(active), editors = car.editors.intersect(active))) }
    var km by remember { mutableStateOf(car.km.toString()) }
    val mileage = km.toIntOrNull() ?: -1
    val minimum = car.entries.maxOfOrNull { it.km ?: 0 } ?: 0
    val warning = if (mileage < minimum) "Укажите пробег не меньше $minimum км" else null
    val phone = LocalPhone.current
    var image by remember { mutableStateOf<ByteArray?>(null) }
    var failure by remember { mutableStateOf("") }
    // В старых карточках автоматически составленное имя хранится как обычная строка.
    val originalYear = car.year?.toString().orEmpty()
    val automaticName = car.name.isNotBlank() && car.name == vehicleName(car.make, car.model, originalYear)
    var typedName by remember { mutableStateOf<String?>(null) }
    // Год относится к выбранной модели. При возврате к ней восстанавливаем ввод.
    val originalSelection = modelKey(car.make, car.model)
    val years = remember { mutableStateMapOf<Pair<String, String>, String>() }
    val selection = modelKey(draft.make, draft.model)
    val year = years[selection] ?: if (selection == originalSelection) originalYear else ""
    val generated = vehicleName(draft.make, draft.model, year)
    val name = typedName ?: if (automaticName) generated else car.name
    var hex by remember { mutableStateOf((car.paint ?: DEFAULT_PAINT).toString(16).padStart(6, '0')) }
    val yearOk = year.isEmpty() || year.toIntOrNull() in 1886..2100
    val colorOk = hex.matches(Regex("[0-9a-fA-F]{6}"))
    fun choose(make: String, model: String) {
        if (draft.make == make && draft.model == model) return
        val next = modelKey(make, model)
        if (selection == next) {
            draft = draft.copy(make = make, model = model)
            return
        }
        // Год могли ввести до выбора марки или модели.
        if (selection.second.isEmpty() && (selection.first.isEmpty() || selection.first == next.first) &&
            selection in years && year.isNotEmpty() && next !in years) {
            years[next] = year
            years.remove(selection)
        }
        draft = draft.copy(make = make, model = model, body = suggestedBody(make, model)?.name.orEmpty())
    }
    fun chooseMake(make: String) {
        if (make != draft.make) choose(make, "")
    }
    Field("Название автомобиля", name, 120) { typedName = it }
    Field("Марка", draft.make, 40, change = ::chooseMake)
    Choices(catalogue.keys.toList(), draft.make, { it }, ::chooseMake)
    Field("Модель", draft.model, 60) { choose(draft.make, it) }
    modelsFor(draft.make).takeIf { it.isNotEmpty() }?.let { models ->
        Choices(models.keys.toList(), draft.model, { it }) { choose(draft.make, it) }
    }
    Field("Год выпуска", year, 4, keyboard = KeyboardType.Number, error = if (yearOk) null else "Год от 1886 до 2100") { years[selection] = it }
    BodyPicker(draft) { draft = draft.copy(body = it.name) }
    val palette = listOf(DEFAULT_PAINT,0x222326,0xf5f4ed,0x173660,0xb32630,0x216451,0xf1ad27,0x704638,0x5589c1)
    val names = listOf("Серебристый","Чёрный","Белый","Тёмно-синий","Красный","Зелёный","Жёлтый","Коричневый","Голубой")
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        palette.forEachIndexed { index, rgb ->
            TextButton({ draft = draft.copy(paint = rgb); hex = rgb.toString(16).padStart(6, '0') }) {
                Box(Modifier.size(20.dp).background(Color(0xff000000.toInt() or rgb), androidx.compose.foundation.shape.CircleShape))
                Text(" " + names[index])
            }
        }
    }
    Field("Цвет HEX", hex, 6, error = if (colorOk) null else "Шесть знаков, например ABB1B6") {
        hex = it
        if (it.matches(Regex("[0-9a-fA-F]{6}"))) draft = draft.copy(paint = it.toInt(16))
    }
    val preview = remember(image) { image?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() } }
    if (preview != null) Image(preview, "Обложка", Modifier.fillMaxWidth().height(160.dp))
    else VehicleArt(draft, Modifier.fillMaxWidth().height(146.dp))
    Row(Modifier.horizontalScroll(rememberScrollState())) {
        for (camera in listOf(false, true)) TextButton({
            phone.pickPhotos(camera, 1, { picked ->
                picked.firstOrNull()?.let { image = it.full; draft = draft.copy(cover = true); failure = "" }
            }, { failure = it })
        }) { Text(if (camera) "Снять авто" else "Выбрать обложку") }
        if (draft.cover) TextButton({ image = null; draft = draft.copy(cover = false) }) { Text("Вернуть рисунок") }
    }
    if (failure.isNotBlank()) Text(failure)
    Field("Госномер", draft.plate, 20) { draft = draft.copy(plate = it) }
    Field("VIN", draft.vin, 17) { draft = draft.copy(vin = it.uppercase()) }
    Field("Двигатель", draft.engine, 80) { draft = draft.copy(engine = it) }
    val display = name.trim().ifBlank { generated }
    Field("Пробег, км", km, 8, keyboard = KeyboardType.Number, error = warning) { km = it }
    Field("Покупка и заметки", draft.info, 3000, multiline = true) { draft = draft.copy(info = it) }
    if (car.owner == me) {
        Text("Кому доступна машина", style = MaterialTheme.typography.titleMedium)
        Toggle("Вся семья, включая новых участников", draft.everyone) {
            draft = draft.copy(everyone = it, readers = emptySet())
        }
        if (!draft.everyone && draft.readers.isEmpty() && draft.editors.isEmpty()) Text("Только я")
        members.filter { it.id != me }.forEach { member ->
            Text(member.name)
            val id = member.id
            Choices(if (draft.everyone) listOf(1, 2) else listOf(0, 1, 2),
                if (draft.edits(id)) 2 else if (draft.sees(id)) 1 else 0,
                { listOf("Скрыто", "Просмотр", "Правки")[it] }) { role ->
                draft = draft.copy(
                    readers = if (role == 1 && !draft.everyone) draft.readers + id else draft.readers - id,
                    editors = if (role == 2) draft.editors + id else draft.editors - id,
                )
            }
        }
    }
    MainButton("Сохранить автомобиль", modifier = Modifier.fillMaxWidth(), busy = busy,
        enabled = yearOk && colorOk && display.isNotBlank() && warning == null, onClick = {
            val updated = draft.copy(
                name = display, year = year.toIntOrNull(), km = mileage,
                body = if (draft.body == "GOLF") draft.shape().name else draft.body,
                tasks = draft.tasks.map {
                    it.copy(assigned = it.assigned?.takeIf { id -> id in active && draft.sees(id) })
                },
            )
            save(updated, image?.let { Base64.encode(it) })
        })
}

@Composable
internal fun EntryForm(car: Car, task: GarageTask?, today: String, busy: Boolean, save: (Car, List<String>) -> Unit) {
    val phone = LocalPhone.current
    var title by remember { mutableStateOf(task?.title.orEmpty()) }
    var kind by remember { mutableStateOf(if (task == null) ServiceKind.NOTE else ServiceKind.REPAIR) }
    var date by remember { mutableStateOf(today) }
    var details by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var photos by remember { mutableStateOf(emptyList<String>()) }
    var error by remember { mutableStateOf("") }
    Choices(ServiceKind.entries, kind, { it.label }) { kind = it }
    Field("Название", title, 120) { title = it }
    Field("Дата ГГГГ-ММ-ДД", date, 10, error = dateError(date)) { date = it }
    CalendarButton(date) { date = it }
    Field("Пробег, км", km, 8, keyboard = KeyboardType.Number, error = kmError(km)) { km = it }
    Field("Фактические расходы, ₽", amount, 13, keyboard = KeyboardType.Decimal, error = amountError(amount)) { amount = it }
    Field("Описание, сервис, работы и запчасти", details, 3000, multiline = true) { details = it }
    if (photos.size < 4) Row {
        for (camera in listOf(false, true)) TextButton(onClick = {
            phone.pickPhotos(camera, 4 - photos.size, { picked ->
                val next = photos + picked.take(4 - photos.size).map { Base64.encode(it.full) }
                if (next.sumOf { it.length } > 5_500_000) error = "Снимки занимают больше 4 МБ"
                else { photos = next; error = "" }
            }, { error = it })
        }) { Text(if (camera) "Снять" else "Из галереи") }
    }
    photos.indices.forEach { index ->
        TextButton({ photos = photos.filterIndexed { i, _ -> i != index }; error = "" }) {
            Text("Снимок ${index + 1} · Убрать")
        }
    }
    if (error.isNotEmpty()) Text(error)
    MainButton(if (task == null) "Сохранить запись" else "Выполнено · Записать в историю",
        modifier = Modifier.fillMaxWidth(), busy = busy,
        enabled = title.isNotBlank() && amountError(amount) == null && kmError(km) == null && dateError(date) == null,
        onClick = {
            val entry = ServiceEntry(Ids.newId(), title.trim(), date, kind, details, km.toIntOrNull(), parseKopecks(amount), task?.source, photos.isNotEmpty(),
                extraPhotos = (photos.size - 1).coerceAtLeast(0))
            save(car.record(entry, task?.id), photos)
        })
}

@Composable
internal fun TaskForm(car: Car, members: List<MemberInfo>, task: GarageTask?, source: String?, busy: Boolean, save: (Car) -> Unit) {
    var draft by remember { mutableStateOf(task ?: GarageTask(Ids.newId(), "", source = source)) }
    var amount by remember { mutableStateOf(task?.estimate?.let { rubles(it).substringBefore(' ') }.orEmpty()) }
    var km by remember { mutableStateOf(task?.atKm?.toString().orEmpty()) }
    val monthsError = if ((draft.everyMonths ?: 1) in 1..120) null else "Укажите от 1 до 120 месяцев"
    val repeatError = if (draft.everyKm == 0) "Интервал должен быть больше нуля" else null
    Field("Что сделать", draft.title, 120) { draft = draft.copy(title = it) }
    Choices(Urgency.entries, draft.priority, { it.label }) { draft = draft.copy(priority = it) }
    Field("Оценка, ₽", amount, 13, keyboard = KeyboardType.Decimal, error = amountError(amount)) { amount = it }
    Text("Напомнить в «Сегодня» при первом из двух условий")
    Field("Дата ГГГГ-ММ-ДД", draft.due.orEmpty(), 10, error = dateError(draft.due)) { draft = draft.copy(due = it.ifBlank { null }) }
    CalendarButton(draft.due.orEmpty()) { draft = draft.copy(due = it) }
    Field("При пробеге, км", km, 8, keyboard = KeyboardType.Number, error = kmError(km)) { km = it }
    Text("Повторять после выполнения (необязательно)")
    Field("Через сколько км", draft.everyKm?.toString().orEmpty(), 6, keyboard = KeyboardType.Number, error = repeatError) {
        if (it.isEmpty() || (it.all(Char::isDigit) && it.toIntOrNull() != null)) draft = draft.copy(everyKm = it.toIntOrNull())
    }
    Field("Через сколько месяцев (1–120)", draft.everyMonths?.toString().orEmpty(), 3, keyboard = KeyboardType.Number, error = monthsError) {
        if (it.isEmpty() || (it.all(Char::isDigit) && it.toIntOrNull() != null)) draft = draft.copy(everyMonths = it.toIntOrNull())
    }
    Text("Кто займётся")
    Choices(listOf<String?>(null) + members.map { it.id }.filter { car.sees(it) }, draft.assigned,
        { id -> members.find { it.id == id }?.name ?: "Не назначено" }) { draft = draft.copy(assigned = it) }
    MainButton("Сохранить дело", modifier = Modifier.fillMaxWidth(), busy = busy,
        enabled = draft.title.isNotBlank() && amountError(amount) == null && kmError(km) == null &&
            dateError(draft.due) == null && monthsError == null && repeatError == null,
        onClick = {
            val next = draft.copy(estimate = parseKopecks(amount), atKm = km.toIntOrNull())
            save(car.copy(tasks = if (task == null) car.tasks + next else car.tasks.map { if (it.id == task.id) next else it }))
        })
}

@Composable
internal fun Tasks(car: Car, members: List<MemberInfo>, today: String, editAllowed: Boolean, focus: String?,
                   edit: (GarageTask?) -> Unit, finish: (GarageTask) -> Unit, save: (Car) -> Unit) {
    var done by remember { mutableStateOf(false) }
    Choices(listOf(false, true), done, { if (it) "Выполненные" else "Открытые" }) { done = it }
    if (done) {
        val history = car.entries.filter { it.completedTask != null }.sortedByDescending { it.date }
        if (history.isEmpty()) Text("Пока нет выполненных дел")
        history.forEach { entry ->
            Text(entry.title, style = MaterialTheme.typography.titleMedium)
            Text(listOfNotNull(entry.date, entry.km?.let { "$it км" }, entry.cost?.let(::rubles)).joinToString(" · "))
            car.entries.find { it.id == entry.source }?.let { Text("По записи «${it.title}»") }
        }
        return
    }
    if (editAllowed) MainButton("Добавить дело", { edit(null) }, Modifier.fillMaxWidth())
    if (car.tasks.isEmpty()) Text("Дел пока нет")
    val ordered = car.ordered()
    ordered.find { it.id == focus }?.let { due ->
        Text("Напоминание · " + due.title, style = MaterialTheme.typography.titleLarge)
        if (editAllowed) TextButton({ finish(due) }) { Text("Записать выполнение") }
    }
    ordered.forEachIndexed { index, task ->
        if (ordered.getOrNull(index - 1)?.priority != task.priority)
            Text(task.priority.label, style = MaterialTheme.typography.titleLarge)
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(task.title, style = MaterialTheme.typography.titleMedium)
                task.estimate?.let { Text("Оценка — " + rubles(it)) }
                task.due?.let { Text("К $it") }
                task.atKm?.let { Text("При $it км") }
                task.everyKm?.let { Text("Повтор через $it км") }
                task.everyMonths?.let { Text("Повтор через $it мес.") }
                if (task.reached(today, car.km)) Text("Пора выполнить", color = MaterialTheme.colorScheme.error)
                members.find { it.id == task.assigned }?.let { Text(it.name) }
                car.entries.find { it.id == task.source }?.let { Text("По записи «${it.title}»") }
                if (editAllowed) Row(Modifier.horizontalScroll(rememberScrollState())) {
                    TextButton(onClick = { finish(task) }) { Text("Выполнено") }
                    TextButton(onClick = { edit(task) }) { Text("Изменить") }
                    if (index > 0 && ordered[index - 1].priority == task.priority) TextButton(onClick = {
                        save(car.copy(tasks = ordered.toMutableList().apply { add(index - 1, removeAt(index)) }))
                    }) { Text("Выше") }
                    if (ordered.getOrNull(index + 1)?.priority == task.priority) TextButton(onClick = {
                        save(car.copy(tasks = ordered.toMutableList().apply { add(index + 1, removeAt(index)) }))
                    }) { Text("Ниже") }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CalendarButton(value: String, choose: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    TextButton({ open = true }) { Text("Выбрать в календаре") }
    if (!open) return
    val millis = runCatching { LocalDate.parse(value).takeIf { it.year in 1900..2100 }?.toEpochDays()?.times(86400000L) }.getOrNull()
    val state = rememberDatePickerState(initialSelectedDateMillis = millis)
    DatePickerDialog(onDismissRequest = { open = false }, confirmButton = {
        TextButton({
            state.selectedDateMillis?.let { choose(LocalDate.fromEpochDays((it / 86400000L).toInt()).toString()) }
            open = false
        }) { Text("Выбрать") }
    }, dismissButton = { TextButton({ open = false }) { Text("Отмена") } }) {
        DatePicker(state)
    }
}
