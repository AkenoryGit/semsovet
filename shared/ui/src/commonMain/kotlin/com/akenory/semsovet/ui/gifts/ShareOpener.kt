package com.akenory.semsovet.ui.gifts

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.gifts.LinkPreviews
import com.akenory.semsovet.core.gifts.WishFilters
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.ui.components.InfoSheet
import com.akenory.semsovet.ui.components.LocalShares
import com.akenory.semsovet.ui.components.LocalSheets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * «Поделиться → Семсовет» (02-gifts п. 2.2, шаг 2.8): ссылка из магазина или скриншот — шторка «В мой список»
 * поверх любого экрана: ссылка (и по ней название, цена, картинка) или фото уже на месте, осталось «Сохранить».
 * Без входа — подождёт входа; без семьи — объяснить, что желания живут в семье.
 */
@Composable
fun ShareOpener(session: Session) {
    val shares = LocalShares.current
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val item by shares.item.collectAsState()
    val state by session.state.collectAsState()
    val familyState by session.family.state.collectAsState()
    val account = (state as? SessionState.SignedIn)?.account
    LaunchedEffect(item, account?.personId, familyState?.family?.id, familyState == null) {
        val shared = item ?: return@LaunchedEffect
        val me = account ?: return@LaunchedEffect
        val current = familyState ?: return@LaunchedEffect
        // take() меняет ключи эффекта — дальше работа идёт не в нём, иначе отменилась бы на полпути.
        shares.take()
        val family = current.family
        if (family == null) {
            sheets.show { InfoSheet("Сначала — семья", "Желания живут в семье: создайте её или войдите по приглашению, потом поделитесь ещё раз.") }
            return@LaunchedEffect
        }
        val child = family.members.firstOrNull { it.id == me.personId }?.role == Role.CHILD
        val (link, hint) = shared.text?.let(LinkPreviews::shared) ?: (null to null)
        scope.launch {
            val wishes = Wishes.active(session.gifts.wishes(me.personId).first())
            val categories = WishFilters.categories(session.family.settings().first())
            sheets.show {
                WishSheet(session, me.personId, wishes, null, child = child, categories = categories, start = WishStart(link, hint, shared.photos))
            }
        }
    }
}
