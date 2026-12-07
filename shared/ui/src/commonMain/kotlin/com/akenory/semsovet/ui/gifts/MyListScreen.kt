package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.akenory.semsovet.core.gifts.PriceInput
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.gifts.WishPhoto
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.files.Photo
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalPhone
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import com.akenory.semsovet.core.gifts.Price
import kotlinx.coroutines.delay
import androidx.compose.runtime.LaunchedEffect
import kotlinx.datetime.LocalDate
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.family.Upcoming
import com.akenory.semsovet.core.family.ImportantDates
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.selection.toggleable

/** Категории желаний семьи (шаг 2.5) — дают «Подарки»; шторки берут их при открытии. */
val LocalWishCategories = compositionLocalOf { Wishes.CATEGORIES }

const val WISH_TITLE_FIELD_TAG = "wish_title"
const val RECEIVED_CARD_TAG = "received_card"

/** Пауза после ввода ссылки перед превью: дописывают — не дёргаем сервер на каждую букву. */
private const val PREVIEW_PAUSE_MS = 600L

/** Чем заполнить новую шторку, когда поделились из другого приложения (шаг 2.8). */
data class WishStart(val link: String? = null, val hint: String? = null, val photos: List<Photo> = emptyList())

fun receivedTag(id: String) = "received-$id"
const val WISH_PRICE_FIELD_TAG = "wish_price"
const val WISH_LINKS_FIELD_TAG = "wish_links"
const val WISH_NOTE_FIELD_TAG = "wish_note"

fun wishTag(id: String) = "wish-$id"

fun gripTag(id: String) = "grip-$id"

/**
 * «Мой список» (02-gifts п. 2.1, макет «2. Мой список»): желания по важности с номером, порядок —
 * перетаскиванием за точки справа (и действиями «Выше» / «Ниже» для TalkBack и VoiceOver). Голосов, броней и
 * комментариев здесь нет — даже их числа. Нажатие на желание — шторка правки; главная кнопка — «Желание».
 * У ребёнка (02-gifts п. 2.1) — крупные картинки в две колонки и главная кнопка «Сфотографировать»: желание из
 * одного фото, название допишут взрослые.
 *
 * @param scroll прокрутка — из вкладки, над веткой по ширине.
 */
@Composable
fun MyListScreen(
    session: Session,
    personId: String,
    all: List<Wish>,
    onBack: (() -> Unit)?,
    scroll: ScrollState,
    child: Boolean = false,
    received: Upcoming? = null,
    today: LocalDate? = null,
) {
    // Полученные — в «Исполнено» внизу (шаг 2.6), порядок и номера — у остальных.
    val wishes = remember(all) { Wishes.active(all) }
    val fulfilled = remember(all) { Wishes.fulfilled(all) }
    var showDone by rememberSaveable { mutableStateOf(false) }
    // «Нет» на «Вам подарили?» — до следующего повода.
    var askedOff by rememberSaveable { mutableStateOf("") }
    val askKey = received?.let { "${it.date.id}/${it.next}" }
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val phone = LocalPhone.current
    val categories = LocalWishCategories.current
    val scope = rememberCoroutineScope()
    var childError: String? by remember { mutableStateOf(null) }
    var sending by remember { mutableStateOf(false) }
    val gap = 8.dp
    val gapPx = with(LocalDensity.current) { gap.toPx() }
    // Перетаскивание: свой порядок на время жеста, сдвиг пальца и высоты строк.
    var order by remember(wishes) { mutableStateOf(wishes.map { it.id }) }
    var dragged by remember { mutableStateOf<String?>(null) }
    var offset by remember { mutableFloatStateOf(0f) }
    val heights = remember { mutableMapOf<String, Int>() }

    fun move(id: String, to: Int) {
        val from = wishes.indexOfFirst { it.id == id }
        if (from < 0 || to !in wishes.indices || from == to) return
        val position = Wishes.moved(wishes, from, to)
        scope.launch { session.gifts.move(personId, id, position) }
    }

    fun settle(id: String) {
        var i = order.indexOf(id)
        while (offset > 0 && i < order.lastIndex) {
            val step = (heights[order[i + 1]] ?: break) + gapPx
            if (offset < step / 2) break
            order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
            offset -= step
            i++
        }
        while (offset < 0 && i > 0) {
            val step = (heights[order[i - 1]] ?: break) + gapPx
            if (-offset < step / 2) break
            order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
            offset += step
            i--
        }
    }

    fun drop() {
        val id = dragged ?: return
        dragged = null
        offset = 0f
        move(id, order.indexOf(id))
    }

    Column(Modifier.fillMaxSize()) {
        BackTopBar("Мой список", onBack)
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(gap),
            ) {
                childError?.let { Text(it, modifier = Modifier.padding(horizontal = Spacing.xs), style = SemsovetTheme.type.bodyMedium, color = colors.kumachText) }
                if (received != null && today != null && wishes.isNotEmpty() && askedOff != askKey) {
                    ReceivedCard(received, onYes = { sheets.show { ReceivedSheet(session, personId, wishes, today) } }, onNo = { askedOff = askKey.orEmpty() })
                }
                if (wishes.isEmpty()) {
                    Muted(
                        if (child) {
                            "Здесь — то, что тебе хочется. Сфотографируй игрушку или картинку — взрослые увидят и допишут название."
                        } else {
                            "Здесь — то, что вам хочется. Добавьте первое желание: название, примерная цена, ссылка. Семья увидит список, а вы не увидите, кто что выбрал."
                        },
                    )
                } else if (child) {
                    ChildGrid(session, wishes) { wish -> sheets.show { WishSheet(session, personId, wishes, wish, child = true, categories = categories) } }
                } else {
                    Muted("Порядок важен: №1 — самое желанное. Потяните за точки справа, чтобы поменять.")
                    val byId = wishes.associateBy { it.id }
                    order.forEachIndexed { index, id ->
                        val wish = byId[id] ?: return@forEachIndexed
                        key(id) {
                            WishRow(
                                session = session,
                                number = index + 1,
                                wish = wish,
                                modifier = Modifier
                                    .onSizeChanged { heights[id] = it.height }
                                    .zIndex(if (dragged == id) 1f else 0f)
                                    .graphicsLayer { translationY = if (dragged == id) offset else 0f },
                                grip = Modifier
                                    .pointerInput(id, wishes) {
                                        detectVerticalDragGestures(
                                            onDragStart = { dragged = id; offset = 0f },
                                            onDragEnd = { drop() },
                                            onDragCancel = { drop() },
                                        ) { change, dy ->
                                            change.consume()
                                            offset += dy
                                            settle(id)
                                        }
                                    }
                                    // Своя ветка доступности: «Выше» и «Ниже» — у точек, а не у всей строки.
                                    .semantics(mergeDescendants = true) {
                                        contentDescription = "Перетащить, чтобы поменять порядок"
                                        customActions = listOfNotNull(
                                            CustomAccessibilityAction("Выше") { move(id, index - 1); true }.takeIf { index > 0 },
                                            CustomAccessibilityAction("Ниже") { move(id, index + 1); true }.takeIf { index < order.lastIndex },
                                        )
                                    },
                                onClick = { sheets.show { WishSheet(session, personId, wishes, wish, categories = categories) } },
                            )
                        }
                    }
                    Muted("Голосов, броней и комментариев здесь нет — даже их числа. Пусть будет сюрприз.")
                }
                if (fulfilled.isNotEmpty()) {
                    TextAction(
                        if (showDone) "Скрыть исполненные" else "Исполнено: ${fulfilled.size}",
                        onClick = { showDone = !showDone },
                        modifier = Modifier.offset(x = (-12).dp),
                    )
                    if (showDone) {
                        fulfilled.forEach { wish ->
                            DoneRow(session, wish, onClick = { sheets.show { ReturnSheet(session, personId, wish) } })
                        }
                    }
                }
            }
            if (child) {
                // Ребёнку — сразу камера: снял — желание в конце списка, без названия.
                MainButton("Сфотографировать", busy = sending, onClick = {
                    childError = null
                    phone.pickPhotos(camera = true, max = 1, onPicked = { picked ->
                        sending = true
                        scope.launch {
                            when (val sent = session.photos.upload(Scope.wish(personId), picked.first())) {
                                is Outcome.Ok -> session.gifts.save(
                                    personId, null,
                                    Wish(id = Ids.newId(), title = "", position = Wishes.newPosition(wishes), photos = listOf(sent.value)),
                                )
                                is Outcome.Failed -> childError = sent.message
                            }
                            sending = false
                        }
                    }, onFail = { childError = it })
                }, modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l))
            } else {
                MainButton(
                    "Желание",
                    onClick = { sheets.show { WishSheet(session, personId, wishes, null, categories = categories) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}

/** «Вам подарили что-то на день рождения?» — после повода, не дольше 14 дней (02-gifts п. 2.1, 2.4). */
@Composable
private fun ReceivedCard(received: Upcoming, onYes: () -> Unit, onNo: () -> Unit) {
    val colors = SemsovetTheme.colors
    Column(
        Modifier.fillMaxWidth().clip(Corners.card).background(colors.blush).padding(Spacing.m).testTag(RECEIVED_CARD_TAG),
        verticalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        Text("Вам подарили что-то из списка ${ImportantDates.onText(received.date)}?", style = SemsovetTheme.type.titleMedium, color = colors.ink)
        Text("Отметьте полученное — оно уйдёт в «Исполнено».", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Chip("Да", selected = false, onClick = onYes)
            Chip("Нет", selected = false, onClick = onNo)
        }
    }
}

/** Что из списка получено: отмеченное уходит в «Исполнено» с сегодняшним днём. */
@Composable
private fun ColumnScope.ReceivedSheet(session: Session, personId: String, wishes: List<Wish>, today: LocalDate) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(setOf<String>()) }
    Text("Что получено?", style = SemsovetTheme.type.titleLarge, color = SemsovetTheme.colors.ink)
    wishes.forEach { wish ->
        val on = wish.id in picked
        Row(
            Modifier.fillMaxWidth().heightIn(min = Sizes.button).clip(Corners.card)
                .toggleable(value = on, role = Role.Checkbox, onValueChange = { picked = if (it) picked + wish.id else picked - wish.id })
                .testTag(receivedTag(wish.id))
                .padding(horizontal = Spacing.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        ) {
            Text(if (on) "✓" else "○", style = SemsovetTheme.type.titleMedium, color = SemsovetTheme.colors.kumachText)
            Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.bodyLarge, color = SemsovetTheme.colors.ink)
        }
    }
    MainButton("Сохранить", onClick = {
        scope.launch {
            wishes.filter { it.id in picked }.forEach { session.gifts.save(personId, it, it.copy(done = today)) }
            sheets.hide()
        }
    }, modifier = Modifier.fillMaxWidth())
}

/** Исполненное: название и когда получено. */
@Composable
private fun DoneRow(session: Session, wish: Wish, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Row(
        Modifier.fillMaxWidth().clip(Corners.card).background(colors.tile).clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 56.dp).padding(horizontal = Spacing.m, vertical = Spacing.s).testTag(wishTag(wish.id)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        WishThumb(session, wish.photos, size = 40.dp)
        Column(Modifier.weight(1f)) {
            Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.titleMedium, color = colors.inkMuted)
            wish.done?.let { Text("Получено ${Dates.dayMonth(it)}", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted) }
        }
    }
}

/** Исполненное по ошибке — вернуть в список (в конец). */
@Composable
private fun ColumnScope.ReturnSheet(session: Session, personId: String, wish: Wish) {
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.titleLarge, color = SemsovetTheme.colors.ink)
    Text("Получено ${wish.done?.let(Dates::dayMonth).orEmpty()}. Не то — верните желание в список.", style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted)
    MainButton("Вернуть в список", onClick = {
        scope.launch {
            session.gifts.save(personId, wish, wish.copy(done = null))
            sheets.hide()
        }
    }, modifier = Modifier.fillMaxWidth())
}

/** Список ребёнка: крупные картинки в две колонки, короткая подпись; без фото — название на плашке. */
@Composable
private fun ChildGrid(session: Session, wishes: List<Wish>, onOpen: (Wish) -> Unit) {
    val colors = SemsovetTheme.colors
    wishes.chunked(2).forEach { pair ->
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            pair.forEach { wish ->
                Column(
                    Modifier.weight(1f).clip(Corners.card).background(colors.tile)
                        .clickable(role = Role.Button) { onOpen(wish) }
                        .testTag(wishTag(wish.id)),
                ) {
                    val photo = wish.photos.firstOrNull()
                    if (photo != null) {
                        PhotoImage(session, photo.thumb, Modifier.fillMaxWidth().aspectRatio(1f), description = Wishes.shownTitle(wish))
                    }
                    Text(
                        Wishes.shownTitle(wish),
                        modifier = Modifier.padding(Spacing.m),
                        style = SemsovetTheme.type.titleMedium,
                        color = if (wish.title.isEmpty()) colors.inkMuted else colors.ink,
                        maxLines = 2,
                    )
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs), style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted)
}

/** Строка желания: номер, первое фото, название, «≈ 6 000 ₽ · Дом», точки для перетаскивания (48 dp). */
@Composable
private fun WishRow(session: Session, number: Int, wish: Wish, modifier: Modifier, grip: Modifier, onClick: () -> Unit) {
    val colors = SemsovetTheme.colors
    Row(
        modifier
            .fillMaxWidth()
            .clip(Corners.card)
            .background(colors.tile)
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 72.dp)
            .padding(start = Spacing.m, end = Spacing.xs, top = Spacing.m, bottom = Spacing.m)
            .testTag(wishTag(wish.id)),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Text(
            number.toString(),
            modifier = Modifier.width(30.dp),
            style = SemsovetTheme.type.headlineSmall,
            color = colors.kumachText,
            textAlign = TextAlign.Center,
        )
        WishThumb(session, wish.photos)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(Wishes.shownTitle(wish), style = SemsovetTheme.type.titleMedium, color = colors.ink)
            Wishes.subtitle(wish)?.let { Text(it, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted) }
        }
        Box(grip.size(Sizes.button).testTag(gripTag(wish.id)), contentAlignment = Alignment.Center) {
            Icon(Icons.Grip, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
        }
    }
}

/**
 * Новое желание или правка своего (02-gifts п. 2.2): ссылки, название, цена «примерно» (можно вилкой),
 * категория, заметка, до пяти фото (шаг 2.2а: уходят на сервер сразу, запись — по «Сохранить»). Название и
 * картинка по ссылке — шаг 2.8. У сохранённого — «Удалить».
 *
 * @param wishes список сейчас: новое желание встаёт в конец.
 * @param child список ребёнка: хватает одного фото, название допишут взрослые.
 * @param ideaFor имя получателя — шторка тайной идеи (шаг 2.7): запись и фото уходят в `gift:<человек>`, автор — [me].
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.WishSheet(
    session: Session,
    personId: String,
    wishes: List<Wish>,
    wish: Wish?,
    child: Boolean = false,
    categories: List<String> = Wishes.CATEGORIES,
    ideaFor: String? = null,
    me: String? = null,
    start: WishStart? = null,
) {
    val idea = ideaFor != null
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val phone = LocalPhone.current
    val scope = rememberCoroutineScope()
    var photos by remember { mutableStateOf(wish?.photos.orEmpty()) }
    var sending by remember { mutableStateOf(false) }
    var photoError: String? by remember { mutableStateOf(null) }
    var viewing: Int? by remember { mutableStateOf(null) }

    fun send(picked: List<Photo>) {
        sending = true
        photoError = null
        scope.launch {
            for (photo in picked) {
                when (val sent = session.photos.upload(if (idea) Scope.gift(personId) else Scope.wish(personId), photo)) {
                    is Outcome.Ok -> photos = (photos + sent.value).take(Wishes.PHOTOS_MAX)
                    is Outcome.Failed -> {
                        photoError = sent.message
                        break
                    }
                }
            }
            sending = false
        }
    }

    var links by remember { mutableStateOf(start?.link ?: Wishes.linksText(wish?.links.orEmpty())) }
    var title by remember { mutableStateOf(wish?.title ?: start?.takeIf { it.link == null }?.hint.orEmpty()) }
    var price by remember { mutableStateOf(Wishes.priceInput(wish?.price)) }
    var category by remember { mutableStateOf(wish?.category) }
    var note by remember { mutableStateOf(wish?.note.orEmpty()) }
    var titleError: String? by remember { mutableStateOf(null) }
    var priceError: String? by remember { mutableStateOf(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    // Скриншот, которым поделились (шаг 2.8), — сразу на сервер, как из галереи.
    LaunchedEffect(Unit) { start?.photos?.takeIf { it.isNotEmpty() }?.let(::send) }

    // Ссылка → название, цена и картинка со страницы магазина (шаг 2.8): только в пустые поля, свои не трогаем.
    var previewed by remember { mutableStateOf(wish?.links?.firstOrNull()) }
    var looking by remember { mutableStateOf(false) }
    val firstLink = Wishes.links(links).firstOrNull()
    LaunchedEffect(firstLink) {
        val link = firstLink?.takeIf { it != previewed } ?: return@LaunchedEffect
        if (link != start?.link) delay(PREVIEW_PAUSE_MS)
        previewed = link
        if (title.isNotBlank() && price.isNotBlank() && photos.isNotEmpty()) return@LaunchedEffect
        val found = try {
            looking = true
            session.gifts.preview(link)
        } finally {
            looking = false
        }
        if (title.isBlank()) (found?.title ?: start?.hint)?.let { title = it }
        if (price.isBlank()) found?.price?.let { price = Wishes.priceInput(Price(it)) }
        val image = found?.image
        if (photos.isEmpty() && image != null) {
            session.photos.fetch(image)?.let { bytes -> phone.photoFrom(bytes) { photo -> if (photo != null && photos.isEmpty()) send(listOf(photo)) } }
        }
    }

    Text(
        when {
            start != null -> "В мой список"
            idea -> if (wish == null) "Тайная идея" else "Идея"
            wish == null -> "Новое желание"
            else -> "Желание"
        },
        style = SemsovetTheme.type.titleLarge,
        color = colors.ink,
    )
    if (idea) Text("$ideaFor её не увидит. Остальные — в списке, с пометкой, чья идея; голосуют и бронируют как обычно.", style = SemsovetTheme.type.bodyMedium, color = colors.inkMuted)
    TextInput(
        "Ссылка", links, { links = it }, placeholder = "ozon.ru/product/…",
        helper = if (looking) "Смотрим страницу магазина…" else "Название и цена подтянутся сами. Несколько ссылок — через пробел",
        tag = WISH_LINKS_FIELD_TAG, words = false,
    )
    TextInput("Название", title, { title = it; titleError = null }, placeholder = "Наушники с шумодавом", error = titleError, tag = WISH_TITLE_FIELD_TAG)
    TextInput(
        "Цена, примерно", price, { price = it; priceError = null },
        placeholder = "6 000", helper = "Можно вилкой: «10–15 тыс.»", error = priceError, tag = WISH_PRICE_FIELD_TAG, words = false,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Категория", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            // Категории семьи; у желания своя, которой в списке уже нет (переименовали), — тоже видна.
            (categories + listOfNotNull(wish?.category?.takeIf { it !in categories })).forEach { name ->
                Chip(name, selected = category == name, onClick = { category = if (category == name) null else name })
            }
        }
    }
    PhotosField(
        session, photos, sending, photoError,
        onAdd = { camera -> phone.pickPhotos(camera, Wishes.PHOTOS_MAX - photos.size, ::send) { photoError = it } },
        onOpen = { viewing = it },
    )
    viewing?.let { start ->
        PhotoViewer(session, photos, start, onClose = { viewing = null }, onRemove = { index ->
            photos = photos.filterIndexed { i, _ -> i != index }
            viewing = null
        })
    }
    TextInput("Заметка", note, { note = it }, placeholder = "Размер, цвет, «любой из этих двух»", tag = WISH_NOTE_FIELD_TAG)
    MainButton("Сохранить", busy = sending, onClick = {
        val name = Wishes.title(title)
        val parsed = Wishes.price(price)
        // Ребёнку хватает фото: пустое название допишут взрослые. Слишком длинное — ошибка у всех.
        val titleOk = Wishes.canSave(name, photos.size, child) && (name != null || title.isBlank())
        titleError = if (!titleOk) Wishes.TITLE_WRONG else null
        priceError = (parsed as? PriceInput.Wrong)?.message
        if (titleOk && parsed is PriceInput.Ok && !sending) {
            val after = Wish(
                id = wish?.id ?: Ids.newId(),
                title = name.orEmpty(),
                position = wish?.position ?: Wishes.newPosition(wishes),
                price = parsed.price,
                links = Wishes.links(links),
                category = category,
                note = Wishes.note(note),
                photos = photos,
                done = wish?.done,
                ideaBy = wish?.ideaBy ?: me.takeIf { idea },
            )
            scope.launch {
                if (idea) session.gifts.saveIdea(personId, wish, after) else session.gifts.save(personId, wish, after)
                sheets.hide()
            }
        }
    }, modifier = Modifier.fillMaxWidth())
    if (wish != null) {
        TextAction(if (confirmDelete) "Точно удалить? Нажмите ещё раз" else if (idea) "Удалить идею" else "Удалить желание", onClick = {
            if (!confirmDelete) {
                confirmDelete = true
            } else {
                scope.launch {
                    if (idea) session.gifts.deleteIdea(personId, wish.id) else session.gifts.delete(personId, wish.id)
                    sheets.hide()
                }
            }
        }, modifier = Modifier.offset(x = (-12).dp))
    }
}
