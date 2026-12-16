package com.akenory.semsovet.ui.garage

import androidx.compose.foundation.horizontalScroll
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
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, choose: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            Chip(label(option), selected == option, { choose(option) })
        }
    }
}

@Composable
internal fun CarForm(car: Car, members: List<MemberInfo>, me: String, busy: Boolean, save: (Car) -> Unit) {
    val active = members.map { it.id }.toSet()
    var draft by remember { mutableStateOf(car.copy(readers = car.readers.intersect(active), editors = car.editors.intersect(active))) }
    var km by remember { mutableStateOf(car.km.toString()) }
    val mileage = km.toIntOrNull() ?: -1
    val minimum = car.entries.maxOfOrNull { it.km ?: 0 } ?: 0
    val warning = if (mileage < minimum) "Укажите пробег не меньше $minimum км" else null
    Field("Марка, модель и год", draft.name, 120) { draft = draft.copy(name = it) }
    Field("Пробег, км", km, 8, keyboard = KeyboardType.Number, error = warning) { km = it }
    Field("Номер, VIN, двигатель, покупка и заметки", draft.info, 3000, multiline = true) { draft = draft.copy(info = it) }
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
        enabled = draft.name.isNotBlank() && warning == null, onClick = {
        save(draft.copy(name = draft.name.trim(), km = mileage, tasks = draft.tasks.map {
            it.copy(assigned = it.assigned?.takeIf { id -> id in active && draft.sees(id) })
        }))
    })
}

@Composable
internal fun EntryForm(car: Car, task: GarageTask?, today: String, busy: Boolean, save: (Car, String?) -> Unit) {
    val phone = LocalPhone.current
    var title by remember { mutableStateOf(task?.title.orEmpty()) }
    var kind by remember { mutableStateOf(if (task == null) ServiceKind.NOTE else ServiceKind.REPAIR) }
    var date by remember { mutableStateOf(today) }
    var details by remember { mutableStateOf("") }
    var km by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var photo by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    Choices(ServiceKind.entries, kind, { it.label }) { kind = it }
    Field("Название", title, 120) { title = it }
    Field("Дата ГГГГ-ММ-ДД", date, 10, error = dateError(date)) { date = it }
    Field("Пробег, км", km, 8, keyboard = KeyboardType.Number, error = kmError(km)) { km = it }
    Field("Фактические расходы, ₽", amount, 13, keyboard = KeyboardType.Decimal, error = amountError(amount)) { amount = it }
    Field("Описание, сервис, работы и запчасти", details, 3000, multiline = true) { details = it }
    Row {
        for (camera in listOf(false, true)) TextButton(onClick = {
            phone.pickPhotos(camera, 1, { picked ->
                picked.firstOrNull()?.let { photo = Base64.encode(it.full); error = "" }
            }, { error = it })
        }) { Text(if (camera) "Снять" else "Из галереи") }
    }
    if (photo != null) TextButton(onClick = { photo = null }) { Text("Снимок прикреплён · Убрать") }
    if (error.isNotEmpty()) Text(error)
    MainButton(if (task == null) "Сохранить запись" else "Выполнено · Записать в историю",
        modifier = Modifier.fillMaxWidth(), busy = busy,
        enabled = title.isNotBlank() && amountError(amount) == null && kmError(km) == null && dateError(date) == null,
        onClick = {
            val entry = ServiceEntry(Ids.newId(), title.trim(), date, kind, details, km.toIntOrNull(), parseKopecks(amount), task?.source, photo != null)
            save(car.record(entry, task?.id), photo)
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
    if (editAllowed) MainButton("Добавить дело", { edit(null) }, Modifier.fillMaxWidth())
    if (car.tasks.isEmpty()) Text("Дел пока нет")
    val ordered = car.ordered()
    ordered.find { it.id == focus }?.let { due ->
        Text("Напоминание · " + due.title, style = MaterialTheme.typography.titleLarge)
        if (editAllowed) TextButton({ finish(due) }) { Text("Записать выполнение") }
    }
    ordered.forEachIndexed { index, task ->
        OutlinedCard(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                Text(task.priority.label, color = MaterialTheme.colorScheme.primary)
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
                }
            }
        }
    }
}
