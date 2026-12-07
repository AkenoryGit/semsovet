package com.akenory.semsovet.ui.gifts

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.runComposeUiTest
import com.akenory.semsovet.core.family.Profile
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.Price
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSort
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.data.net.addMember
import com.akenory.semsovet.ui.TestPhone
import com.akenory.semsovet.ui.components.SHEET_TAG
import com.akenory.semsovet.ui.shell.TAB_BAR_TAG
import com.akenory.semsovet.ui.shell.tabTag
import com.akenory.semsovet.ui.showApp
import com.akenory.semsovet.ui.waitForText
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Списки семьи (шаг 2.3, 02-gifts п. 2.1): люди с поводом и числом желаний, чужой список, карточка желания. */
@OptIn(ExperimentalTestApi::class)
class FamilyListsUiTest {
    private val s = Money.SPACE

    @Test
    fun othersListsAndWishCard() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        val tema = phone.server.addMember(phone.home, "Тёма", Role.CHILD)
        runBlocking {
            phone.session.gifts.save(anya.id, null, Wish("w1", "Плед", "a", price = Price(3000), links = listOf("ozon.ru/plaid"), category = "Дом", note = "Серый или бежевый"))
            phone.session.gifts.save(anya.id, null, Wish("w2", "Книга", "b"))
            phone.session.gifts.save(tema.id, null, Wish("t1", "", "a"))
        }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        // Сегодня 22.12.2026: у Ани и Тёмы без дат рождения ближайший повод — Новый год.
        waitForText("Новый год · чт 31.12 · через 9 дней · 2 желания\nВы ещё не голосовали")
        onNodeWithText("Новый год · чт 31.12 · через 9 дней · 1 желание\nВы ещё не голосовали").assertExists()

        // Список Ани: она взрослая с телефоном — только смотреть.
        onNodeWithTag(personTag(anya.id)).performClick()
        waitForText("Аня не видит голоса, брони, бюджет и комментарии")
        onNodeWithText("Желание").assertDoesNotExist()
        onNodeWithText("≈ 3${s}000${s}₽ · Дом").assertExists()
        onNodeWithTag(wishTag("w1")).performClick()
        waitForText("№1 в списке · ≈ 3${s}000${s}₽ · Дом")
        onNodeWithText("Серый или бежевый").assertExists()
        onNodeWithTag(linkTag(0)).assertExists()
        onNodeWithText("ozon.ru").assertExists()
        onNodeWithText("Изменить").assertDoesNotExist()

        // Тайное (шаг 2.4): голос, «Беру на себя», комментарий — в области gift:<Аня>.
        onNodeWithText("Тайное — Аня не видит").performScrollTo()
        onNodeWithTag(VOTE_TAG).performScrollTo().performClick()
        waitForText("Вы за этот подарок")
        onNodeWithText("Беру на себя").performScrollTo().performClick()
        waitForText("Вы берёте на себя")
        onNodeWithTag(COMMENT_FIELD_TAG).performScrollTo().performTextInput("На Озоне дешевле")
        onNodeWithText("Отправить").performScrollTo().performClick()
        waitForText("На Озоне дешевле")
        onNodeWithText("Вы · вт 22.12").assertExists()
        val secrets = runBlocking { phone.session.gifts.secrets(anya.id).first() }
        assertEquals(setOf("vote", "booking", "gift_comment"), secrets.map { it.entity }.toSet())
        assertTrue(runBlocking { phone.session.gifts.secrets(phone.home.ownerId).first() }.isEmpty())

        // «Назад»: карточка → список Ани (в строке — голос и бронь) → люди (голос есть — отметки нет).
        phone.back.press()
        waitForText("Аня не видит голоса, брони, бюджет и комментарии")
        onNodeWithText("1 голос, ваш тоже · Вы берёте на себя").assertExists()
        phone.back.press()
        waitForText("Новый год · чт 31.12 · через 9 дней · 2 желания")

        // Тёма — ребёнок: его фото-желание «Новое», взрослый дописывает название.
        onNodeWithTag(personTag(tema.id)).performClick()
        waitForText("Новое")
        onNodeWithText("Без названия").assertExists()
        onNodeWithTag(wishTag("t1")).performClick()
        waitForText("Изменить")
        onNodeWithText("Изменить").performClick()
        waitForText("Желание")
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Самокат")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { phone.session.gifts.wishes(tema.id).first() }.single().title == "Самокат" }
        waitForText("№1 в списке")
        onNodeWithText("Новое").assertDoesNotExist()
        assertEquals("Самокат", runBlocking { phone.session.gifts.wishes(tema.id).first() }.single().title)
    }

    /** Фильтры и сортировки чужого списка (шаг 2.5): номера — как у владельца, порядок — выбранный. */
    @Test
    fun filtersAndSorts() = runComposeUiTest {
        val phone = TestPhone()
        val anya = phone.server.addMember(phone.home!!, "Аня", email = "anya@example.com")
        runBlocking {
            listOf(
                Wish("p", "Плед", "a", price = Price(3000), category = "Дом"),
                Wish("h", "Наушники", "b", price = Price(10_000, 15_000), category = "Техника"),
                Wish("b", "Книга", "c", category = "Книги и хобби"),
                Wish("m", "Кружка", "d", price = Price(800), category = "Дом"),
            ).forEach { phone.session.gifts.save(anya.id, null, it) }
        }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(personTag(anya.id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(personTag(anya.id)).performClick()
        waitForText("Аня не видит голоса, брони, бюджет и комментарии")

        fun top(id: String) = onNodeWithTag(wishTag(id)).fetchSemanticsNode().boundsInRoot.top
        assertTrue(top("p") < top("m"), "по порядку Ани плед выше кружки")
        onNodeWithTag(sortTag(WishSort.CHEAPER)).performClick()
        waitUntil(timeoutMillis = 5_000) { top("m") < top("p") }
        assertTrue(top("h") < top("b"), "без цены — в конце")

        onNodeWithText("Дом").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(wishTag("b"))).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag(wishTag("h")).assertDoesNotExist()
        onNodeWithText("4").assertExists()
        onNodeWithText("до 3${s}000").performScrollTo().performClick()
        onNodeWithTag(wishTag("p")).assertExists()
        onNodeWithText("Дом").performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(wishTag("h"))).fetchSemanticsNodes().isEmpty() && onAllNodes(hasTestTag(wishTag("b"))).fetchSemanticsNodes().isEmpty() }
        onNodeWithTag(wishTag("m")).assertExists()
    }

    /**
     * Поводы (шаг 2.6): у Паши ДР был 15.12 — «Вам подарили?», полученное — в «Исполнено» и обратно. У Ани ДР
     * был 01.12 (больше 14 дней): купленное до него и полученное ею — в «Исполнено»; бюджет Нового года — тайный.
     */
    @Test
    fun occasions() = runComposeUiTest {
        val phone = TestPhone()
        val me = phone.home!!.ownerId
        val anya = phone.server.addMember(phone.home, "Аня", email = "anya@example.com")
        runBlocking {
            phone.session.family.saveProfile(me, Profile(), Profile(birthday = LocalDate(1990, 12, 15)))
            phone.session.family.saveProfile(anya.id, Profile(), Profile(birthday = LocalDate(1992, 12, 1)))
            phone.session.gifts.save(me, null, Wish("m1", "Плед", "a"))
            phone.session.gifts.save(me, null, Wish("m2", "Книга", "b"))
            listOf(Wish("a1", "Шарф", "a"), Wish("a2", "Чай", "b", done = LocalDate(2026, 12, 2)), Wish("a3", "Лампа", "c"))
                .forEach { phone.session.gifts.save(anya.id, null, it) }
            phone.session.gifts.apply(anya.id, listOf(GiftSecrets.bought("a1", me, true, now = phone.server.now - 27L * 86_400_000)))
        }
        fun mine(id: String) = runBlocking { phone.session.gifts.wishes(me).first() }.first { it.id == id }
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(MY_LIST_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(MY_LIST_TAG).performClick()

        // «Да» → отмечаем плед → он в «Исполнено» с сегодняшним днём; «Вернуть в список» — обратно.
        waitForText("Вам подарили что-то из списка на день рождения?")
        onNodeWithText("Да").performClick()
        waitForText("Что получено?")
        onNodeWithTag(receivedTag("m1")).performClick()
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { mine("m1").done == LocalDate(2026, 12, 22) }
        waitForText("Исполнено: 1")
        onNodeWithText("Исполнено: 1").performScrollTo().performClick()
        waitForText("Получено 22.12")
        onNodeWithTag(wishTag("m1")).performScrollTo().performClick()
        waitForText("Вернуть в список")
        onNodeWithText("Вернуть в список").performClick()
        waitUntil(timeoutMillis = 5_000) { mine("m1").done == null }
        // «Нет» — карточка уходит до следующего повода.
        onNodeWithText("Нет").performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(RECEIVED_CARD_TAG)).fetchSemanticsNodes().isEmpty() }

        // Список Ани: шарф подарен до её ДР, чай она получила — оба в «Исполнено»; в списке — лампа.
        phone.back.press()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(personTag(anya.id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(personTag(anya.id)).performClick()
        waitForText("Исполнено: 2")
        onNodeWithTag(wishTag("a3")).assertExists()
        onNodeWithTag(wishTag("a1")).assertDoesNotExist()
        onNodeWithText("Исполнено: 2").performScrollTo().performClick()
        waitForText("Подарено")
        onNodeWithText("Получено 02.12").assertExists()

        // Бюджет ближайшего повода — Нового года.
        onNodeWithTag(BUDGET_TAG).performScrollTo().performClick()
        waitForText("Бюджет на Новый год")
        onNodeWithTag(BUDGET_FIELD_TAG).performTextInput("15000")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText("Бюджет до 15${s}000${s}₽")
        val secrets = runBlocking { phone.session.gifts.secrets(anya.id).first() }
        assertEquals(mapOf("holiday-${com.akenory.semsovet.core.family.Holiday.NEW_YEAR.field}" to 15_000L), GiftSecrets.budgets(secrets))
    }

    /** Тайные идеи (шаг 2.7): «Идея для Ани» — в её тайную область, в списке — «ваша идея», голос — как за желание. */
    @Test
    fun secretIdeas() = runComposeUiTest {
        val phone = TestPhone()
        val me = phone.home!!.ownerId
        val anya = phone.server.addMember(phone.home, "Аня", email = "anya@example.com")
        val tema = phone.server.addMember(phone.home, "Тёма", Role.CHILD)
        showApp(phone)
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(TAB_BAR_TAG)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(tabTag(Tab.GIFTS)).performClick()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(personTag(anya.id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(personTag(anya.id)).performClick()
        waitForText("Список пока пустой — можно предложить тайную идею.")

        onNodeWithText("Идея для Ани").performClick()
        waitForText("Тайная идея")
        onNodeWithText("Аня её не увидит", substring = true).assertExists()
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Чехол для телефона")
        onNodeWithTag(WISH_NOTE_FIELD_TAG).performScrollTo().performTextInput("Старый треснул")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitForText("ваша идея")
        onNodeWithText("Тайные идеи").assertExists()
        val idea = runBlocking { phone.session.gifts.ideas(anya.id).first() }.single()
        assertEquals("Чехол для телефона", idea.title)
        assertEquals(me, idea.ideaBy)
        assertTrue(runBlocking { phone.session.gifts.wishes(anya.id).first() }.isEmpty(), "в списке Ани ничего не появилось")

        // Карточка идеи: «Ваша идея», голос — как за желание.
        onNodeWithTag(wishTag(idea.id)).performClick()
        waitForText("Ваша идея")
        onNodeWithText("Старый треснул").assertExists()
        onNodeWithTag(VOTE_TAG).performScrollTo().performClick()
        waitForText("Вы за этот подарок")
        phone.back.press()
        waitForText("ваша идея · 1 голос, ваш тоже")

        // Тёма — ребёнок: главная кнопка — «Желание», тайная идея — строкой ниже.
        phone.back.press()
        waitUntil(timeoutMillis = 5_000) { onAllNodes(hasTestTag(personTag(tema.id))).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag(personTag(tema.id)).performClick()
        waitForText("Тайная идея — Тёма не увидит")
        onNodeWithTag(IDEA_TAG).performClick()
        waitForText("Тёма её не увидит", substring = true)
        onNodeWithTag(WISH_TITLE_FIELD_TAG).performTextInput("Самокат")
        onNode(hasText("Сохранить") and hasAnyAncestor(hasTestTag(SHEET_TAG))).performScrollTo().performClick()
        waitUntil(timeoutMillis = 5_000) { runBlocking { phone.session.gifts.ideas(tema.id).first() }.singleOrNull()?.title == "Самокат" }
        assertTrue(runBlocking { phone.session.gifts.wishes(tema.id).first() }.isEmpty())
    }
}
