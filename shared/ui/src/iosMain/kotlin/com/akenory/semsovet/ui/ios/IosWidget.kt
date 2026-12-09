@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class, ExperimentalCoroutinesApi::class, FlowPreview::class)

package com.akenory.semsovet.ui.ios

import com.akenory.semsovet.core.shop.ShopItems
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.core.shop.ShopWidgetData
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSUUID
import platform.Foundation.create
import platform.Foundation.writeToFile
import kotlin.time.Clock

/** Перерисовать виджет «Продукты»: `WidgetCenter` есть только в Swift — iosApp/ContentView.swift. */
interface WidgetReload {
    fun reload()
}

/**
 * Виджет «Продукты» на iPhone (шаг 3.4а). Приложение пишет снимок «нужно купить» в `widget/products.json` общей
 * папки группы приложений, виджет на Swift (iosApp/ProductsWidget) его показывает. С iOS 17 нажатие по плитке
 * дописывает id товара в `widget/bought`; приложение при открытии отмечает эти товары «куплено» и отправляет семье.
 */
internal object IosWidget {
    private const val SNAPSHOT = "products.json"
    private const val BOUGHT = "bought"
    private var reloader: WidgetReload? = null

    private fun dir(): String? =
        NSFileManager.defaultManager.containerURLForSecurityApplicationGroupIdentifier(IosShares.GROUP)?.path?.let { "$it/widget" }

    /** Список изменился (своя отметка, обмен, вход и выход) — новый снимок и перерисовка. Один раз на приложение. */
    fun watch(session: Session, scope: CoroutineScope, reload: WidgetReload) {
        if (reloader != null) return
        reloader = reload
        scope.launch {
            snapshots(session)
                .distinctUntilChanged()
                .debounce(500)
                .catch { }
                .collect { snapshot ->
                    write(ShopWidgetData.encode(snapshot))
                    withContext(Dispatchers.Main) { reload.reload() }
                }
        }
    }

    /** После тихого пуша (шаг 1.9в): снимок сразу, без паузы [watch], — приложение в фоне вот-вот уснёт. */
    suspend fun refresh(session: Session) {
        val reload = reloader ?: return
        write(ShopWidgetData.encode(snapshots(session).first()))
        withContext(Dispatchers.Main) { reload.reload() }
    }

    private fun snapshots(session: Session) = session.state.flatMapLatest { state ->
        if (state !is SessionState.SignedIn) {
            flowOf(ShopWidgetData.signedOut)
        } else {
            combine(session.shop.lists(listOf(ShopLists.PRODUCTS)), session.shop.items(ShopLists.PRODUCTS)) { metas, items ->
                ShopWidgetData.snapshot(metas[ShopLists.PRODUCTS], items)
            }.catch { }
        }
    }

    /** Отметки из виджета: «куплено» — только то, что всё ещё нужно; файл уносится до чтения, чтобы не потерять новые. */
    suspend fun applyBought(session: Session) {
        val me = (session.state.value as? SessionState.SignedIn)?.account?.personId ?: return
        val path = dir()?.let { "$it/$BOUGHT" } ?: return
        val files = NSFileManager.defaultManager
        if (!files.fileExistsAtPath(path)) return
        val taken = NSTemporaryDirectory().trimEnd('/') + "/bought-" + NSUUID().UUIDString
        if (!files.moveItemAtPath(path, toPath = taken, error = null)) return
        val text = files.contentsAtPath(taken)?.toByteArray()?.decodeToString().orEmpty()
        files.removeItemAtPath(taken, error = null)
        val now = Clock.System.now().toEpochMilliseconds()
        ShopWidgetData.bought(text, session.shop.items(ShopLists.PRODUCTS).first()).forEach { item ->
            session.shop.save(ShopLists.PRODUCTS, item, ShopItems.toggle(item, me, now))
        }
    }

    private fun write(text: String) {
        val dir = dir() ?: return
        NSFileManager.defaultManager.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        val bytes = text.encodeToByteArray()
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.toULong()) }
        data.writeToFile("$dir/$SNAPSHOT", atomically = true)
    }
}
