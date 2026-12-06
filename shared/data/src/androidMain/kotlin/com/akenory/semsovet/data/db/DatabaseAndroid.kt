package com.akenory.semsovet.data.db

import android.content.Context
import androidx.room3.Room
import kotlinx.coroutines.Dispatchers

/** База приложения на телефоне: файл `semsovet.db` в личной папке приложения (в облачную копию Google не уходит). */
fun semsovetDatabase(context: Context): SemsovetDatabase {
    val app = context.applicationContext
    val file = app.getDatabasePath(SemsovetDatabase.FILE_NAME)
    return Room.databaseBuilder<SemsovetDatabase>(context = app, name = file.absolutePath).buildSemsovet(Dispatchers.IO)
}
