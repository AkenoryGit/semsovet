package com.akenory.semsovet.ui.gifts

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.gifts.Price
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.core.wire.LinkPreview
import com.akenory.semsovet.ui.components.SharedItem
import com.akenory.semsovet.data.files.Photo
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** «Подарки → Мой список» (шаг 2.1, 02-gifts п. 2.1–2.2): добавить, изменить, порядок перетаскиванием, удалить. */
@OptIn(ExperimentalTestApi::class)
class GiftsUiTest {
    private val s = Money.SPACE

    private fun ComposeUiTest.inSheet(text: String) {
        onNode(hasText(text) and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
    }

    private fun ComposeUiTest.add(title: String, price: String = "", category: String? = null) {
        onNodeWithText("Желание").performClick()
        waitForText("Новое желание")
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput(title)
        if (price.isNotEmpty()) onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextInput(price)
        category?.let { inSheet(it) }
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(SHEET_TAG)).fetchSemanticsNodes().isEmpty() }
    }

    private fun TestPhone.mine(): List<Wish> = runBlocking { session.gifts.wishes(session.family.state.value!!.account.personId).first() }

    @Test
    fun myListAddEditReorderDelete() = runComposeUiTest {
        val phone = TestPhone()
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitForText("Пока пусто — добавьте, что хочется")

        // Без названия не сохраняется, цена — числом.
        onNodeWithText("Желание").performClick()
        onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextInput("дорого")
        inSheet("Сохранить")
        waitForText("Напишите, что хочется — до 80 знаков")
        onNodeWithText("Цена — числом: 6 000 или вилкой 10–15 тыс.").assertExists()
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Кофемолка жерновая")
        onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextClearance()
        onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextInput("6 000")
        inSheet("Дом")
        inSheet("Сохранить")
        waitForText("1 желание · голоса и брони вам не видны")

        onNodeWithTag(MY_LIST_TAG).performClick()
        waitForText("≈ 6${s}000${s}₽ · Дом")
        add("Настольная игра", "10–15 тыс.", "Книги и хобби")
        add("Термокружка")
        waitForText("10–15 тыс.${s}₽ · Книги и хобби")
        assertEquals(listOf("Кофемолка жерновая", "Настольная игра", "Термокружка"), phone.mine().map { it.title })

        // Термокружку перетащили за точки на самый верх: она №1, у остальных порядок тот же.
        val cup = phone.mine().last()
        onNodeWithTag(gripTag(cup.id)).performTouchInput {
            down(center)
            moveBy(Offset(0f, -60f))
            moveBy(Offset(0f, -2000f))
            up()
        }
        waitUntil(timeoutMillis = 5_000) { phone.mine().first().id == cup.id }
        assertEquals(listOf("Термокружка", "Кофемолка жерновая", "Настольная игра"), phone.mine().map { it.title })

        // Правка: цена кофемолки.
        val coffee = phone.mine()[1]
        onNodeWithTag(wishTag(coffee.id)).performClick()
        waitForText("Желание")
        onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextClearance()
        onNodeWithTag(WISH_PRICE_FIELD_TAG).performTextInput("5500")
        inSheet("Сохранить")
        waitForText("≈ 5${s}500${s}₽ · Дом")
        assertEquals(Price(5500), phone.mine()[1].price)

        // Удаление — со вторым нажатием.
        val game = phone.mine()[2]
        onNodeWithTag(wishTag(game.id)).performClick()
        inSheet("Удалить желание")
        inSheet("Точно удалить? Нажмите ещё раз")
        waitUntil(timeoutMillis = 5_000) { phone.mine().size == 2 }
        onNodeWithText("Настольная игра").assertDoesNotExist()
        assertTrue(phone.mine().none { it.id == game.id })
    }

    /**
     * Фото желания (шаг 2.2а): из галереи — сколько выбрали, с камеры — одно; файлы уходят на сервер сразу,
     * в запись — ссылки на большое фото и миниатюру.
     */
    @Test
    fun wishPhotos() = runComposeUiTest {
        val phone = TestPhone()
        phone.actions.photos = listOf(Photo(byteArrayOf(1, 2, 3), byteArrayOf(4, 5)), Photo(byteArrayOf(6, 7, 8), byteArrayOf(9)))
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitForText("Пока пусто — добавьте, что хочется")

        onNodeWithText("Желание").performClick()
        waitForText("Новое желание")
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Рюкзак")
        onNodeWithTag(PHOTO_GALLERY_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(photoTag(1))).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(false, phone.actions.pickedFromCamera)
        assertEquals(4, phone.server.files.size)
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { phone.mine().singleOrNull()?.photos?.size == 2 }
        val first = phone.mine().single().photos.first()
        assertEquals(listOf<Byte>(1, 2, 3), phone.server.files.getValue(first.full.id).toList())
        assertEquals(listOf<Byte>(4, 5), phone.server.files.getValue(first.thumb.id).toList())

        // С камеры — одно фото, оно встаёт третьим.
        onNodeWithTag(MY_LIST_TAG).performClick()
        val bag = phone.mine().single()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(wishTag(bag.id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(wishTag(bag.id)).performClick()
        waitForText("Желание")
        onNodeWithTag(PHOTO_CAMERA_TAG).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(photoTag(2))).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(true, phone.actions.pickedFromCamera)
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { phone.mine().single().photos.size == 3 }
        assertEquals("Рюкзак", phone.mine().single().title)
    }

    /** Ссылка из магазина (шаг 2.8): название, цена и картинка подтягиваются сами; «Поделиться» — шторка «В мой список». */
    @Test
    fun linkPreviewAndShare() = runComposeUiTest {
        val phone = TestPhone()
        phone.server.previews["https://ozon.ru/t/abc"] = LinkPreview("Плед «Облако»", "https://cdn.example.com/pled.jpg", 3490)
        phone.server.shop["https://cdn.example.com/pled.jpg"] = byteArrayOf(7, 7, 7)
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitForText("Пока пусто — добавьте, что хочется")

        onNodeWithText("Желание").performClick()
        waitForText("Новое желание")
        onNodeWithTag(WISH_LINKS_FIELD_TAG).performTextInput("ozon.ru/t/abc")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Плед «Облако»")).fetchSemanticsNodes().isNotEmpty() }
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(photoTag(0))).fetchSemanticsNodes().isNotEmpty() }
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { phone.mine().singleOrNull() != null }
        val wish = phone.mine().single()
        assertEquals("Плед «Облако»", wish.title)
        assertEquals(Price(3490), wish.price)
        assertEquals(listOf("ozon.ru/t/abc"), wish.links)
        assertEquals(listOf<Byte>(7, 7, 7), phone.server.files.getValue(wish.photos.single().full.id).toList())

        // «Поделиться» из магазина: превью магазин не отдал — название из текста, которым поделились.
        phone.shares.open(SharedItem(text = "Наушники Sony https://www.wildberries.ru/catalog/1/detail.aspx"))
        waitForText("В мой список")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasText("Наушники Sony")).fetchSemanticsNodes().isNotEmpty() }
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { phone.mine().size == 2 }
        assertEquals("Наушники Sony", phone.mine().last().title)
        assertEquals(listOf("https://www.wildberries.ru/catalog/1/detail.aspx"), phone.mine().last().links)

        // Скриншот: фото уже в шторке, осталось название.
        phone.shares.open(SharedItem(photos = listOf(Photo(byteArrayOf(1), byteArrayOf(2)))))
        waitForText("В мой список")
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(photoTag(0))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Как на скриншоте")
        inSheet("Сохранить")
        waitUntil(timeoutMillis = 5_000) { phone.mine().size == 3 }
        assertEquals(1, phone.mine().last().photos.size)
    }
}
