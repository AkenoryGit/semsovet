package com.akenory.semsovet.data.db

import androidx.room3.Room
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO

/** База приложения на iPhone: файл `semsovet.db` в папке Application Support приложения ([folder]). */
fun semsovetDatabase(folder: String): SemsovetDatabase =
    Room.databaseBuilder<SemsovetDatabase>(name = "$folder/${SemsovetDatabase.FILE_NAME}").buildSemsovet(Dispatchers.IO)

/** База в памяти — для тестов на iPhone-симуляторе. */
fun inMemorySemsovetDatabase(): SemsovetDatabase =
    Room.inMemoryDatabaseBuilder<SemsovetDatabase>().buildSemsovet(Dispatchers.IO)
