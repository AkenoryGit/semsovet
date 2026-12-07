package com.akenory.semsovet.android

import android.app.Application
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.androidSession

/** Приложение: вход и данные телефона — одни на всё время жизни процесса, окно их не пересоздаёт. */
class SemsovetApplication : Application() {
    val session: Session by lazy {
        val version = packageManager.getPackageInfo(packageName, 0).versionName.orEmpty()
        androidSession(this, version)
    }
}
