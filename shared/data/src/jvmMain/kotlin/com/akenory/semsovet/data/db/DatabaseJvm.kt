package com.akenory.semsovet.data.db

import androidx.room3.Room
import kotlinx.coroutines.Dispatchers

/** База в файле [path] на компьютере — для тестов (перезапуск телефона, переходы версий). */
fun semsovetDatabase(path: String): SemsovetDatabase =
    Room.databaseBuilder<SemsovetDatabase>(name = path).buildSemsovet(Dispatchers.IO)

/** База в памяти — для тестов. */
fun inMemorySemsovetDatabase(): SemsovetDatabase =
    Room.inMemoryDatabaseBuilder<SemsovetDatabase>().buildSemsovet(Dispatchers.IO)
