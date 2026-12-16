package com.akenory.semsovet.ui.garage

import androidx.compose.foundation.horizontalScroll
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
    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
        Checkbox(on, change)
        Text(label)
    }
}

@Composable
private fun Field(label: String, value: String, max: Int = 120, change: (String) -> Unit) {
    OutlinedTextField(value, { if (it.length <= max) change(it) }, Modifier.fillMaxWidth(),
        label = { Text(label) }, singleLine = max <= 120)
}

@Composable
private fun <T> Choices(options: List<T>, selected: T, label: (T) -> String, choose: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { option ->
            FilterChip(selected == option, { choose(option) }, { Text(label(option)) })
        }
    }
}

@Composable
internal fun CarForm(car: Car, members: List<MemberInfo>, me: String, busy: Boolean, save: (Car) -> Unit) {
    val active = members.map { it.id }.toSet()
    var draft by remember { mutableStateOf(car.copy(readers = car.readers.intersect(active), editors = car.editors.intersect(active))) }
    var km by remember { mutableStateOf(car.km.toString()) }
    Field("Марка, модель и год", draft.name) { draft = draft.copy(name = it) }
    Field("Пробег, км", km, 8) { km = it }
    Field("Номер, VIN, двигатель, покупка и заметки", draft.info, 3000) { draft = draft.copy(info = it) }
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
    val mileage = km.toIntOrNull() ?: -1
    val minimum = car.entries.maxOfOrNull { it.km ?: 0 } ?: 0
    if (mileage < minimum) Text("Пробег должен быть не меньше $minimum км")
    Button(enabled = !busy && draft.name.isNotBlank() && mileage >= minimum, onClick = {
        save(draft.copy(name = draft.name.trim(), km = mileage, tasks = draft.tasks.map {
            it.copy(assigned = it.assigned?.takeIf { id -> id in active && draft.sees(id) })
        }))
    }) { Text("Сохранить автомобиль") }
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
    Field("Название", title) { title = it }
    Field("Дата ГГГГ-ММ-ДД", date, 10) { date = it }
    Field("Пробег, км", km, 8) { km = it }
    Field("Фактические расходы, ₽", amount, 13) { amount = it }
    Field("Описание, сервис, работы и запчасти", details, 3000) { details = it }
    Row {
        for (camera in listOf(false, true)) TextButton(onClick = {
            phone.pickPhotos(camera, 1, { picked ->
                picked.firstOrNull()?.let { photo = Base64.encode(it.full); error = "" }
            }, { error = it })
        }) { Text(if (camera) "Снять" else "Из галереи") }
    }
    if (photo != null) TextButton(onClick = { photo = null }) { Text("Снимок прикреплён · Убрать") }
    if (error.isNotEmpty()) Text(error)
    Button(enabled = !busy && title.isNotBlank(), onClick = {
        val cost = parseKopecks(amount)
        if ((amount.isNotBlank() && cost == null) || (km.isNotBlank() && km.toIntOrNull() == null)) {
            error = "Проверьте сумму и пробег"
        } else {
            val entry = ServiceEntry(Ids.newId(), title.trim(), date, kind, details, km.toIntOrNull(), cost, task?.source, photo != null)
            val next = runCatching { car.record(entry, task?.id) }.getOrNull()
            if (next == null) error = "Проверьте дату" else save(next, photo)
        }
    }) { Text(if (task == null) "Сохранить запись" else "Выполнено · Записать в историю") }
}

@Composable
internal fun TaskForm(car: Car, members: List<MemberInfo>, task: GarageTask?, source: String?, busy: Boolean, save: (Car) -> Unit) {
    var draft by remember { mutableStateOf(task ?: GarageTask(Ids.newId(), "", source = source)) }
    var amount by remember { mutableStateOf(task?.estimate?.let { rubles(it).substringBefore(' ') }.orEmpty()) }
    var km by remember { mutableStateOf(task?.atKm?.toString().orEmpty()) }
    var error by remember { mutableStateOf("") }
    Field("Что сделать", draft.title) { draft = draft.copy(title = it) }
    Choices(Urgency.entries, draft.priority, { it.label }) { draft = draft.copy(priority = it) }
    Field("Оценка, ₽", amount, 13) { amount = it }
    Text("Напомнить в «Сегодня» при первом из двух условий")
    Field("Дата ГГГГ-ММ-ДД", draft.due.orEmpty(), 10) { draft = draft.copy(due = it.ifBlank { null }) }
    Field("При пробеге, км", km, 8) { km = it }
    Text("Повторять после выполнения (необязательно)")
    Field("Через сколько км", draft.everyKm?.toString().orEmpty(), 6) {
        if (it.isEmpty() || it.toIntOrNull() != null) draft = draft.copy(everyKm = it.toIntOrNull())
    }
    Field("Через сколько месяцев (1–120)", draft.everyMonths?.toString().orEmpty(), 3) {
        if (it.isEmpty() || it.toIntOrNull() != null) draft = draft.copy(everyMonths = it.toIntOrNull())
    }
    Text("Кто займётся")
    Choices(listOf<String?>(null) + members.map { it.id }.filter { car.sees(it) }, draft.assigned,
        { id -> members.find { it.id == id }?.name ?: "Не назначено" }) { draft = draft.copy(assigned = it) }
    if (error.isNotBlank()) Text(error)
    Button(enabled = !busy && draft.title.isNotBlank(), onClick = {
        val cost = parseKopecks(amount)
        if ((amount.isNotBlank() && cost == null) || (km.isNotBlank() && km.toIntOrNull() == null)) {
            error = "Проверьте сумму и пробег"
        } else {
            val next = draft.copy(estimate = cost, atKm = km.toIntOrNull())
            save(car.copy(tasks = if (task == null) car.tasks + next else car.tasks.map { if (it.id == task.id) next else it }))
        }
    }) { Text("Сохранить дело") }
}

@Composable
internal fun Tasks(car: Car, members: List<MemberInfo>, today: String, editAllowed: Boolean,
                   edit: (GarageTask?) -> Unit, finish: (GarageTask) -> Unit, save: (Car) -> Unit) {
    if (editAllowed) Button(onClick = { edit(null) }) { Text("Добавить дело") }
    if (car.tasks.isEmpty()) Text("Дел пока нет")
    val ordered = car.ordered()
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
