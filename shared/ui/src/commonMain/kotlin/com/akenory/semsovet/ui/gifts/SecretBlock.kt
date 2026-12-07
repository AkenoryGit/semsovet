package com.akenory.semsovet.ui.gifts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.format.Money
import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.gifts.PriceInput
import com.akenory.semsovet.core.gifts.SecretEdit
import com.akenory.semsovet.core.gifts.SecretRecord
import com.akenory.semsovet.core.gifts.Wish
import com.akenory.semsovet.core.gifts.WishSecret
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.ui.components.Chip
import com.akenory.semsovet.ui.components.Group
import com.akenory.semsovet.ui.components.Icons
import com.akenory.semsovet.ui.components.ListRow
import com.akenory.semsovet.ui.components.RowIcon
import com.akenory.semsovet.ui.components.SectionTitle
import com.akenory.semsovet.ui.components.TextAction
import com.akenory.semsovet.ui.components.TextInput
import com.akenory.semsovet.ui.family.SwitchMark
import com.akenory.semsovet.ui.theme.SemsovetTheme
import com.akenory.semsovet.ui.theme.Spacing
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

const val VOTE_TAG = "gift_vote"
const val COMMENT_FIELD_TAG = "gift_comment"
const val SHARE_FIELD_TAG = "gift_share"

/** Кто что делает — для подписей: номер человека → имя, сам — «вы». */
class GiftPeople(val me: String, private val names: Map<String, String>) {
    fun name(id: String): String = if (id == me) "вы" else names[id] ?: "кто-то из семьи"

    /** С большой буквы — в начале строки. */
    fun title(id: String): String = name(id).replaceFirstChar { it.uppercase() }
}

/**
 * «Тайное» в карточке чужого желания (02-gifts п. 2.3, шаг 2.4): голос, «Беру на себя» или «Скидываемся»,
 * «Куплено», комментарии. Записи — в области `gift:<получатель>`: сервер не отдаёт их получателю, поэтому на его
 * телефоне этого блока не из чего собрать.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SecretBlock(session: Session, recipient: String, recipientName: String, wish: Wish, records: List<SecretRecord>, people: GiftPeople, clock: () -> Long, zone: TimeZone) {
    val colors = SemsovetTheme.colors
    val scope = rememberCoroutineScope()
    val me = people.me
    val secret = GiftSecrets.parse(records)[wish.id] ?: WishSecret()
    val taker = secret.takerId
    var comment by remember(wish.id) { mutableStateOf("") }
    var commentError: String? by remember(wish.id) { mutableStateOf(null) }
    val myShare = secret.shares.firstOrNull { it.by == me }
    var amount by remember(wish.id, myShare?.amount) { mutableStateOf(myShare?.amount?.let { Money.group(it).replace(Money.SPACE, ' ') }.orEmpty()) }

    fun send(edits: List<SecretEdit>) {
        scope.launch { session.gifts.apply(recipient, edits) }
    }

    SectionTitle("Тайное — $recipientName не видит")
    Group {
        val voted = me in secret.voters
        ListRow(
            if (voted) "Вы за этот подарок" else "За этот подарок",
            if (secret.voters.isEmpty()) "Пока никто не голосовал" else "${GiftSecrets.votesText(secret.voters.size)}: ${secret.voters.joinToString(", ") { people.name(it) }}",
            leading = { RowIcon(Icons.Heart) },
            modifier = Modifier.testTag(VOTE_TAG).toggleable(value = voted, role = Role.Switch, onValueChange = { on ->
                send(GiftSecrets.vote(records, wish.id, me, on, Ids::newId))
            }),
            trailing = { SwitchMark(voted) },
        )
        when {
            secret.bought -> ListRow(
                "Куплено",
                secret.boughtBy?.let { "Отметка: ${people.name(it)}" },
                leading = { RowIcon(Icons.Gift) },
            )
            taker != null -> ListRow(
                if (taker == me) "Вы берёте на себя" else "Берёт ${people.name(taker)}",
                "Чтобы двое не купили одно и то же",
                leading = { RowIcon(Icons.Gift) },
            )
            secret.group -> ListRow(
                GiftSecrets.poolText(secret, wish.price),
                secret.shares.joinToString(", ") { s -> people.title(s.by) + (s.amount?.let { " — ${Money.rub(it)}" } ?: "") },
                leading = { RowIcon(Icons.Gift) },
            )
            else -> Unit
        }
    }
    // Действия — не больше трёх сразу: что можно сделать сейчас.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        when {
            secret.bought -> if (GiftSecrets.canMarkBought(secret, me)) {
                Chip("Ещё не куплено", selected = false, onClick = { send(listOf(GiftSecrets.bought(wish.id, me, false, clock()))) })
            }
            taker == me -> {
                Chip("Куплено", selected = false, onClick = { send(listOf(GiftSecrets.bought(wish.id, me, true, clock()))) })
                Chip("Снять бронь", selected = false, onClick = { send(listOf(GiftSecrets.release(wish.id))) })
            }
            taker != null -> Unit
            secret.group && myShare != null -> {
                Chip("Куплено", selected = false, onClick = { send(listOf(GiftSecrets.bought(wish.id, me, true, clock()))) })
                Chip("Выйти из общего", selected = false, onClick = {
                    // Последний вышел — общего подарка больше нет.
                    val last = secret.shares.size == 1
                    send(GiftSecrets.leave(records, wish.id, me) + listOfNotNull(GiftSecrets.release(wish.id).takeIf { last }))
                })
            }
            secret.group -> Chip("Участвую", selected = false, onClick = { send(GiftSecrets.share(records, wish.id, me, null, Ids::newId)) })
            else -> {
                Chip("Беру на себя", selected = false, onClick = { send(listOf(GiftSecrets.take(wish.id, me))) })
                Chip("Скидываемся", selected = false, onClick = { send(GiftSecrets.startGroup(records, wish.id, me, Ids::newId)) })
            }
        }
    }
    if (secret.group && myShare != null && !secret.bought) {
        fun saveShare() = send(GiftSecrets.share(records, wish.id, me, (Wishes.price(amount) as? PriceInput.Ok)?.price?.min, Ids::newId))
        TextInput(
            "Вношу, ₽", amount, { amount = it }, placeholder = "2 000", helper = "Просто запись — деньги не переводятся",
            tag = SHARE_FIELD_TAG, words = false, onDone = ::saveShare,
        )
        TextAction("Записать долю", onClick = ::saveShare, modifier = Modifier.offset(x = (-12).dp))
    }

    SectionTitle("Комментарии")
    if (secret.comments.isNotEmpty()) {
        Column(Modifier.padding(horizontal = Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            secret.comments.forEach { c ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("${people.title(c.by)} · ${Dates.short(Dates.day(c.at, zone))}", style = SemsovetTheme.type.bodySmall, color = colors.inkMuted)
                    Text(c.text, style = SemsovetTheme.type.bodyLarge, color = colors.ink)
                }
            }
        }
    }
    TextInput(
        "Комментарий", comment, { comment = it; commentError = null },
        placeholder = "«на Озоне дешевле»", error = commentError, tag = COMMENT_FIELD_TAG,
    )
    TextAction("Отправить", onClick = {
        val edit = GiftSecrets.comment(wish.id, me, comment, clock(), Ids.newId())
        if (edit == null) {
            commentError = if (comment.isBlank()) null else GiftSecrets.COMMENT_WRONG
        } else {
            comment = ""
            send(listOf(edit))
        }
    }, modifier = Modifier.offset(x = (-12).dp))
}
