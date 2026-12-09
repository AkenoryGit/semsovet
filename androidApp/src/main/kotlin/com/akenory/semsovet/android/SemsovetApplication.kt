package com.akenory.semsovet.android

import android.app.Application
import com.akenory.semsovet.core.shop.ShopLists
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.data.account.androidSession
import com.akenory.semsovet.data.sync.Syncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Приложение: вход и данные телефона — одни на всё время жизни процесса, окно их не пересоздаёт. */
class SemsovetApplication : Application() {
    val session: Session by lazy {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        androidSession(this, version)
    }

    /** Обмен с сервером (шаг 1.9а): пока окно на экране — его включает и выключает [MainActivity]. */
    val syncer: Syncer by lazy {
        Syncer(session, CoroutineScope(SupervisorJob() + Dispatchers.Default), onNotices = { AndroidNotices.post(this, it) })
    }

    private val background = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Виджет «Продукты» (шаг 3.4): список изменился — своя отметка, обмен, вход и выход — перерисовать.
        background.launch {
            session.state
                .flatMapLatest { state ->
                    if (state is SessionState.SignedIn) session.shop.items(ShopLists.PRODUCTS).catch { emit(emptyList()) } else flowOf(emptyList())
                }
                .map { items -> items.map { Triple(it.id, it.name, it.need) } }
                .distinctUntilChanged()
                .debounce(500)
                .catch { }
                .collect { runCatching { ShopWidget.refresh(this@SemsovetApplication) } }
        }
        // Тихие пуши (шаг 1.9в): вошли — токен Firebase этого телефона; серверу его сообщит обмен.
        background.launch {
            session.state
                .map { (it as? SessionState.SignedIn)?.account?.personId }
                .distinctUntilChanged()
                .filterNotNull()
                .collect { session.pushToken(runCatching { FirebasePush.token(this@SemsovetApplication) }.getOrNull()) }
        }
    }
}
