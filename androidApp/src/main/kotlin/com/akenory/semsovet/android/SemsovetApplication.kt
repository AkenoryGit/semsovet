package com.akenory.semsovet.android

import android.app.Application
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.androidSession
import com.akenory.semsovet.data.sync.Syncer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** Приложение: вход и данные телефона — одни на всё время жизни процесса, окно их не пересоздаёт. */
class SemsovetApplication : Application() {
    val session: Session by lazy {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        androidSession(this, version)
    }

    /** Обмен с сервером (шаг 1.9а): пока окно на экране — его включает и выключает [MainActivity]. */
    val syncer: Syncer by lazy { Syncer(session, CoroutineScope(SupervisorJob() + Dispatchers.Default)) }
}
