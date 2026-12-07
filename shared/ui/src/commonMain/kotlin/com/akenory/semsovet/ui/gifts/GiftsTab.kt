package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.LocalSheets
import com.akenory.semsovet.ui.components.MainButton
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.shell.LocalWide
import com.akenory.semsovet.ui.shell.TopBar
import com.akenory.semsovet.ui.shell.TwoPane
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing

const val MY_LIST_TAG = "gifts-my"

/** Что открыто в «Подарках» — строкой, над веткой «широкий / узкий»: "" — люди, «my» — «Мой список». */
object GiftRoutes {
    const val MY = "my"
}

/**
 * Вкладка «Подарки» (02-gifts п. 2.1): сначала «Мой список», списки семьи — шаг 2.3. На сложенном Fold и
 * iPhone «Мой список» открывается поверх, на разложенном — справа. Желания и прокрутка списка хранятся здесь,
 * над веткой по ширине: сложение Fold их не сбрасывает.
 */
@Composable
fun GiftsTab(session: Session, account: Account, route: String, onRoute: (String) -> Unit) {
    val wishesFlow = remember(account.personId) { session.gifts.wishes(account.personId) }
    val mine by wishesFlow.collectAsState(emptyList())
    val family by session.family.state.collectAsState()
    val child = family?.family?.members?.firstOrNull { it.id == account.personId }?.role == Role.CHILD
    val myScroll = rememberScrollState()
    val wide = LocalWide.current
    val myOpen = route == GiftRoutes.MY
    TwoPane(
        list = {
            if (myOpen && !wide) {
                MyListScreen(session, account.personId, mine, onBack = { onRoute("") }, scroll = myScroll, child = child)
            } else {
                GiftsOverview(session, account.personId, mine, child, selected = wide && myOpen, showButton = !(wide && myOpen)) { onRoute(GiftRoutes.MY) }
            }
        },
        detail = {
            if (myOpen) {
                MyListScreen(session, account.personId, mine, onBack = null, scroll = myScroll, child = child)
            } else {
                Box(Modifier.fillMaxSize().padding(Spacing.xxl), contentAlignment = Alignment.Center) {
                    Text(
                        "Выберите слева, чей список открыть",
                        modifier = Modifier.widthIn(max = 320.dp),
                        style = SemsovetTheme.type.bodyMedium,
                        color = SemsovetTheme.colors.inkMuted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        },
    )
}

/** Люди семьи карточками; первая — «Мой список». Главная кнопка — «Желание» (в свой список). */
@Composable
private fun GiftsOverview(session: Session, personId: String, mine: List<Wish>, child: Boolean, selected: Boolean, showButton: Boolean, onMy: () -> Unit) {
    val sheets = LocalSheets.current
    val scroll: ScrollState = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        TopBar("Подарки")
        Box(Modifier.weight(1f).fillMaxWidth()) {
            Column(
                Modifier.fillMaxSize().verticalScroll(scroll).padding(start = Spacing.screen, end = Spacing.screen, top = Spacing.xs, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.cardGap),
            ) {
                Group {
                    ListRow(
                        "Мой список",
                        if (mine.isEmpty()) "Пока пусто — добавьте, что хочется" else "${Wishes.count(mine.size)} · голоса и брони вам не видны",
                        leading = { RowIcon(Icons.Gift) },
                        modifier = Modifier.testTag(MY_LIST_TAG),
                        selected = selected,
                        onClick = onMy,
                    )
                }
            }
            if (showButton) {
                MainButton(
                    "Желание",
                    onClick = { sheets.show { WishSheet(session, personId, mine, null, child) } },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(Spacing.l),
                )
            }
        }
    }
}
