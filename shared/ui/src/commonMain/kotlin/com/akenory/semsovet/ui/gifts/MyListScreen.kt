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
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.BackTopBar
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.theme.Corners
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Sizes
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch

const val WISH_TITLE_FIELD_TAG = "wish_title"
const val WISH_PRICE_FIELD_TAG = "wish_price"
const val WISH_LINKS_FIELD_TAG = "wish_links"
const val WISH_NOTE_FIELD_TAG = "wish_note"

fun wishTag(id: String) = "wish-$id"

fun gripTag(id: String) = "grip-$id"

/**
 * «Мой список» (02-gifts п. 2.1, макет «2. Мой список»): желания по важности с номером, порядок —
 * перетаскиванием за точки справа (и действиями «Выше» / «Ниже» для TalkBack и VoiceOver). Голосов, броней и
 * комментариев здесь нет — даже их числа. Нажатие на желание — шторка правки; главная кнопка — «Желание».
 *
 * @param scroll прокрутка — из вкладки, над веткой по ширине.
 */
@Composable
fun MyListScreen(session: Session, personId: String, wishes: List<Wish>, onBack: (() -> Unit)?, scroll: ScrollState) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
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
                if (wishes.isEmpty()) {
                    Muted("Здесь — то, что вам хочется. Добавьте первое желание: название, примерная цена, ссылка. Семья увидит список, а вы не увидите, кто что выбрал.")
                } else {
                    Muted("Порядок важен: №1 — самое желанное. Потяните за точки справа, чтобы поменять.")
                    val byId = wishes.associateBy { it.id }
                    order.forEachIndexed { index, id ->
                        val wish = byId[id] ?: return@forEachIndexed
                        key(id) {
                            WishRow(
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
                                onClick = { sheets.show { WishSheet(session, personId, wishes, wish) } },
                            )
                        }
                    }
                    Muted("Голосов, броней и комментариев здесь нет — даже их числа. Пусть будет сюрприз.")
                }
            }
            MainButton(
                "Желание",
                onClick = { sheets.show { WishSheet(session, personId, wishes, null) } },
                modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
            )
        }
    }
}

@Composable
private fun Muted(text: String) {
    Text(text, modifier = Modifier.padding(horizontal = Spacing.xs, vertical = Spacing.xs), style = SemsovetTheme.type.bodyMedium, color = SemsovetTheme.colors.inkMuted)
}

/** Строка желания: номер, название, «≈ 6 000 ₽ · Дом», точки для перетаскивания (48 dp). */
@Composable
private fun WishRow(number: Int, wish: Wish, modifier: Modifier, grip: Modifier, onClick: () -> Unit) {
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
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(wish.title.ifEmpty { "Без названия" }, style = SemsovetTheme.type.titleMedium, color = colors.ink)
            Wishes.subtitle(wish)?.let { Text(it, style = SemsovetTheme.type.bodySmall, color = colors.inkMuted) }
        }
        Box(grip.size(Sizes.button).testTag(gripTag(wish.id)), contentAlignment = Alignment.Center) {
            Icon(Icons.Grip, contentDescription = null, tint = colors.inkMuted, modifier = Modifier.size(Sizes.iconSmall))
        }
    }
}

/**
 * Новое желание или правка своего (02-gifts п. 2.2): ссылки, название, цена «примерно» (можно вилкой),
 * категория, заметка. Фото — шаг 2.2, название и картинка по ссылке — шаг 2.8. У сохранённого — «Удалить».
 *
 * @param wishes список сейчас: новое желание встаёт в конец.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColumnScope.WishSheet(session: Session, personId: String, wishes: List<Wish>, wish: Wish?) {
    val colors = SemsovetTheme.colors
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    var links by remember { mutableStateOf(Wishes.linksText(wish?.links.orEmpty())) }
    var title by remember { mutableStateOf(wish?.title.orEmpty()) }
    var price by remember { mutableStateOf(Wishes.priceInput(wish?.price)) }
    var category by remember { mutableStateOf(wish?.category) }
    var note by remember { mutableStateOf(wish?.note.orEmpty()) }
    var titleError: String? by remember { mutableStateOf(null) }
    var priceError: String? by remember { mutableStateOf(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    Text(if (wish == null) "Новое желание" else "Желание", style = SemsovetTheme.type.titleLarge, color = colors.ink)
    TextInput("Ссылка", links, { links = it }, placeholder = "ozon.ru/product/…", helper = "Несколько — через пробел", tag = WISH_LINKS_FIELD_TAG, words = false)
    TextInput("Название", title, { title = it; titleError = null }, placeholder = "Наушники с шумодавом", error = titleError, tag = WISH_TITLE_FIELD_TAG)
    TextInput(
        "Цена, примерно", price, { price = it; priceError = null },
        placeholder = "6 000", helper = "Можно вилкой: «10–15 тыс.»", error = priceError, tag = WISH_PRICE_FIELD_TAG, words = false,
    )
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Категория", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            Wishes.CATEGORIES.forEach { name ->
                Chip(name, selected = category == name, onClick = { category = if (category == name) null else name })
            }
        }
    }
    TextInput("Заметка", note, { note = it }, placeholder = "Размер, цвет, «любой из этих двух»", tag = WISH_NOTE_FIELD_TAG)
    MainButton("Сохранить", onClick = {
        val name = Wishes.title(title)
        val parsed = Wishes.price(price)
        titleError = if (name == null) Wishes.TITLE_WRONG else null
        priceError = (parsed as? PriceInput.Wrong)?.message
        if (name != null && parsed is PriceInput.Ok) {
            val after = Wish(
                id = wish?.id ?: Ids.newId(),
                title = name,
                position = wish?.position ?: Wishes.newPosition(wishes),
                price = parsed.price,
                links = Wishes.links(links),
                category = category,
                note = Wishes.note(note),
            )
            scope.launch {
                session.gifts.save(personId, wish, after)
                sheets.hide()
            }
        }
    }, modifier = Modifier.fillMaxWidth())
    if (wish != null) {
        TextAction(if (confirmDelete) "Точно удалить? Нажмите ещё раз" else "Удалить желание", onClick = {
            if (!confirmDelete) {
                confirmDelete = true
            } else {
                scope.launch {
                    session.gifts.delete(personId, wish.id)
                    sheets.hide()
                }
            }
        }, modifier = Modifier.offset(x = (-12).dp))
    }
}
