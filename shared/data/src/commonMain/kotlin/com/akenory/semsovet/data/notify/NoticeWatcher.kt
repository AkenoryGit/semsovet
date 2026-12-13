package com.akenory.semsovet.data.notify

import com.akenory.semsovet.core.gifts.GiftSecrets
import com.akenory.semsovet.core.notify.Notice
import com.akenory.semsovet.core.notify.NoticeInput
import com.akenory.semsovet.core.notify.Notices
import com.akenory.semsovet.core.notify.ShopListNow
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.core.format.Dates
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

/**
 * Уведомления о новом после обмена (шаг 1.9г): собрать, что сейчас на телефоне, сравнить с тем, что он уже видел
 * ([Notices], правила — в `shared/core`), и запомнить в его базе. Тайное о подарках самому человеку на телефон не
 * приходит, поэтому и в уведомления не попадает. Показывает их платформа — только когда приложение свёрнуто (`Syncer`).
 */
internal class NoticeWatcher(private val session: Session) {
    suspend fun check(now: Long): List<Notice> {
        val me = session.account()?.personId ?: return emptyList()
        val family = session.family.state.value?.family ?: return emptyList()
        val members = family.members.filter { !it.left }
        val others = members.map { it.id }.filter { it != me }
        val listIds = family.shopLists.map { it.id }.ifEmpty { listOf(ShopLists.PRODUCTS) }
        val metas = session.shop.lists(listIds).first()
        val items = session.shop.itemsOf(listIds).first()
        val input = NoticeInput(
            me = me,
            names = members.associate { it.id to it.name },
            lists = listIds.mapNotNull { id -> metas[id]?.let { ShopListNow(it, items[id].orEmpty()) } },
            wishes = session.gifts.wishesOf(others).first(),
            ideas = session.gifts.ideasOf(others).first(),
            secrets = session.gifts.secretsOf(others).first().mapValues { (_, records) -> GiftSecrets.parse(records) },
            shopOn = session.noticeShop.value,
            giftsOn = session.noticeGifts.value,
            // Родственнику область `menu` не приходит — у него здесь пусто.
            wants = session.menu.wants().first(),
            menuDays = session.menu.days().first(),
            today = Dates.day(now, TimeZone.currentSystemDefault()),
            menuOn = session.noticeMenu.value,
        )
        val store = session.store()
        val result = Notices.next(Notices.decode(store.notices()), input, now)
        store.setNotices(Notices.encode(result.state))
        return result.notices
    }
}
