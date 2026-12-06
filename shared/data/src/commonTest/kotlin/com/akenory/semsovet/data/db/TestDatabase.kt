package com.akenory.semsovet.data.db

/** Новая пустая база в памяти: на компьютере (JVM) и на iPhone-симуляторе — тот же SQLite, что в приложении. */
expect fun testDatabase(): SemsovetDatabase
