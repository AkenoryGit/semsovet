package com.akenory.semsovet.data.files

import com.akenory.semsovet.core.gifts.WishPhoto
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Снимок, уже сжатый телефоном (шаг 2.2а): большой — до 1600 px по длинной стороне, миниатюра — до 320 px, оба JPEG. */
class Photo(val full: ByteArray, val thumb: ByteArray)

/**
 * Фото семьи на этом телефоне (шаг 2.2а): отправить на сервер — сначала файлы, потом запись со ссылками на них;
 * получить — с сервера, последние в памяти, чтобы список не мигал. Файлы — неизменные: номер файла не
 * переиспользуется, поэтому память не устаревает.
 */
class PhotosRepo internal constructor(private val session: Session) {
    private val lock = Mutex()
    private val memory = LinkedHashMap<String, ByteArray>()
    private var bytes = 0L

    /** Отправить снимок в [scope]: большой и миниатюру. Нет связи или места — причина для человека. */
    suspend fun upload(scope: Scope, photo: Photo): Outcome<WishPhoto> {
        val full = send(scope, photo.full)
        if (full !is Outcome.Ok) return full as Outcome.Failed
        val thumb = send(scope, photo.thumb)
        if (thumb !is Outcome.Ok) return thumb as Outcome.Failed
        return Outcome.Ok(WishPhoto(full.value, thumb.value))
    }

    /** Байты файла: из памяти или с сервера; не вышло (нет связи, файл удалён) — null. */
    suspend fun load(ref: FileRef): ByteArray? {
        cached(ref.id)?.let { return it }
        val loaded = session.authorized { api, token -> api.file(token, ref.id) }
        return (loaded as? Outcome.Ok)?.value?.also { remember(ref.id, it) }
    }

    /** Картинка магазина из превью ссылки (шаг 2.8): байты как есть, сжимает телефон. */
    suspend fun fetch(url: String): ByteArray? = (session.authorized { api, _ -> api.image(url) } as? Outcome.Ok)?.value

    private suspend fun send(scope: Scope, data: ByteArray): Outcome<FileRef> {
        val sent = session.authorized { api, token -> api.upload(token, scope.key, data, JPEG) }
        if (sent is Outcome.Ok) remember(sent.value.id, data)
        return sent
    }

    private suspend fun cached(id: String): ByteArray? = lock.withLock {
        // Порядок — от давнего к свежему: прочитанное переезжает в конец.
        memory.remove(id)?.also { memory[id] = it }
    }

    private suspend fun remember(id: String, data: ByteArray) = lock.withLock {
        memory.remove(id)?.let { bytes -= it.size }
        memory[id] = data
        bytes += data.size
        while (bytes > MEMORY_BYTES && memory.size > 1) {
            val oldest = memory.keys.first()
            bytes -= memory.remove(oldest)!!.size
        }
    }

    companion object {
        const val JPEG = "image/jpeg"

        /** Сколько держать в памяти: ~ сотня миниатюр и несколько больших. */
        const val MEMORY_BYTES = 24L * 1024 * 1024
    }
}
