package com.akenory.semsovet.android

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopSections
import com.akenory.semsovet.data.account.SessionState
import kotlinx.coroutines.flow.first

/**
 * Виджет «Продукты» (03-shopping п. 3.5, макет 0.6): что нужно купить плитками Кумачом, нажатие по товару — куплено,
 * «+» и заголовок открывают «Покупки». Данные — из базы телефона; после отметки — обмен, если есть сеть.
 */
class ShopWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val state = load(context.applicationContext as SemsovetApplication)
        val open = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(MainActivity.EXTRA_OPEN, MainActivity.OPEN_SHOP)
        provideContent { Content(state, open) }
    }

    /** Что показать: не вошли — null; иначе название списка и нужное по разделам магазина. */
    private class State(val title: String, val items: List<Pair<String, String>>)

    private suspend fun load(app: SemsovetApplication): State? {
        if (app.session.state.value !is SessionState.SignedIn) return null
        val shop = app.session.shop
        val meta = shop.lists(listOf(ShopLists.PRODUCTS)).first()[ShopLists.PRODUCTS]
        val items = shop.items(ShopLists.PRODUCTS).first()
        val need = ShopItems.groups(items, ShopSections.order(meta?.sections)).flatMap { it.items }
        return State(meta?.name ?: ShopLists.PRODUCTS_NAME, need.map { it.id to it.name })
    }

    @Composable
    private fun Content(state: State?, open: Intent) {
        val size = LocalSize.current
        Column(GlanceModifier.fillMaxSize().cornerRadius(22.dp).background(Paper).padding(12.dp)) {
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                val count = state?.items?.size ?: 0
                Text(
                    listOfNotNull(state?.title ?: ShopLists.PRODUCTS_NAME, count.takeIf { it > 0 }?.toString()).joinToString(" · "),
                    modifier = GlanceModifier.defaultWeight().clickable(actionStartActivity(open)),
                    style = TextStyle(color = Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1,
                )
                Box(
                    GlanceModifier.size(40.dp).cornerRadius(20.dp).background(Kumach).clickable(actionStartActivity(open)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("+", style = TextStyle(color = OnKumach, fontSize = 22.sp, fontWeight = FontWeight.Bold))
                }
            }
            Spacer(GlanceModifier.height(8.dp))
            when {
                state == null -> Note("Войдите в Семсовет")
                state.items.isEmpty() -> Note("Всё куплено")
                else -> {
                    // Сколько рядов плиток влезает: заголовок ≈ 52 dp, ряд — 56 dp и 6 dp между рядами.
                    val rows = ((size.height.value - 64) / 62).toInt().coerceIn(1, 4)
                    val shown = state.items.take(rows * COLUMNS)
                    shown.chunked(COLUMNS).forEachIndexed { index, row ->
                        if (index > 0) Spacer(GlanceModifier.height(6.dp))
                        Row(GlanceModifier.fillMaxWidth()) {
                            row.forEachIndexed { i, (itemId, name) ->
                                if (i > 0) Spacer(GlanceModifier.width(6.dp))
                                Box(
                                    GlanceModifier.defaultWeight().height(56.dp).cornerRadius(16.dp).background(Kumach)
                                        .clickable(actionRunCallback<MarkBought>(actionParametersOf(MarkBought.ITEM to itemId))),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        name,
                                        modifier = GlanceModifier.padding(horizontal = 4.dp),
                                        style = TextStyle(color = OnKumach, fontSize = 14.sp, fontWeight = FontWeight.Medium, textAlign = TextAlign.Center),
                                        maxLines = 2,
                                    )
                                }
                            }
                            repeat(COLUMNS - row.size) {
                                Spacer(GlanceModifier.width(6.dp))
                                Spacer(GlanceModifier.defaultWeight())
                            }
                        }
                    }
                    val more = state.items.size - shown.size
                    if (more > 0) {
                        Spacer(GlanceModifier.height(6.dp))
                        Note("и ещё $more")
                    }
                }
            }
        }
    }

    @Composable
    private fun Note(text: String) {
        Text(text, style = TextStyle(color = InkMuted, fontSize = 14.sp))
    }

    companion object {
        private const val COLUMNS = 3

        // Цвета дизайн-системы (tokens.json), светлая и тёмная тема.
        private val Paper = ColorProvider(day = Color(0xFFF6F1E7), night = Color(0xFF1A1816))
        private val Ink = ColorProvider(day = Color(0xFF22201C), night = Color(0xFFF3ECE0))
        private val InkMuted = ColorProvider(day = Color(0xFF696259), night = Color(0xFFB5AB9C))
        private val Kumach = ColorProvider(day = Color(0xFFC8342B), night = Color(0xFFCC3A30))
        private val OnKumach = ColorProvider(day = Color(0xFFFFFDF8), night = Color(0xFFFFFFFF))

        /** Список изменился (своя отметка, обмен) — перерисовать все виджеты. */
        suspend fun refresh(context: Context) = ShopWidget().updateAll(context)
    }
}

/** Нажали на товар в виджете: куплено — как нажатие на плитку; потом обмен, если есть сеть. */
class MarkBought : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val app = context.applicationContext as SemsovetApplication
        val id = parameters[ITEM] ?: return
        val me = (app.session.state.value as? SessionState.SignedIn)?.account?.personId ?: return
        val item = app.session.shop.items(ShopLists.PRODUCTS).first().firstOrNull { it.id == id && it.need } ?: return
        app.session.shop.save(ShopLists.PRODUCTS, item, ShopItems.toggle(item, me, System.currentTimeMillis()))
        ShopWidget.refresh(context)
        app.syncer.syncOnce()
    }

    companion object {
        val ITEM = ActionParameters.Key<String>("item")
    }
}

class ShopWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = ShopWidget()
}
