package com.akenory.semsovet.core.wire

import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.sync.ScopeKind
import kotlinx.serialization.Serializable

/**
 * Файлы (шаг 2.2, architecture.md п. 4): `POST /files?scope=…` — тело запроса и есть файл, ответ —
 * [FileRef]; `GET /files/<id>` — файл, если его область видна спрашивающему. В записи (фото желания и т. п.)
 * хранится [FileRef.encode]: номер, размер и хэш.
 */
object FilePaths {
    const val FILES_PATH = "/files"
}

/** Файл на сервере: [id] — 32 знака hex, [size] — байт, [sha256] — hex, чтобы телефон проверил скачанное. */
@Serializable
data class FileRef(val id: String, val size: Long, val sha256: String) {
    fun encode(): String = "$id:$size:$sha256"

    companion object {
        fun decode(text: String?): FileRef? {
            val parts = text?.split(':') ?: return null
            if (parts.size != 3 || !FileRules.isId(parts[0])) return null
            val size = parts[1].toLongOrNull()?.takeIf { it >= 0 } ?: return null
            return FileRef(parts[0], size, parts[2].takeIf { it.length == 64 && it.all(FileRules::isHex) } ?: return null)
        }
    }
}

/** Пределы и виды файлов: одни и те же на телефоне и на сервере. */
object FileRules {
    /** Фото и скриншоты после сжатия — сотни килобайт; предел с запасом на PNG-скриншот. */
    const val PHOTO_MAX = 20L * 1024 * 1024

    /** Файл сейфа — скан, PDF (этап 5). */
    const val VAULT_MAX = 100L * 1024 * 1024

    /** Место семьи на сервере по умолчанию (настройка сервера); с 80 % — предупреждение. */
    const val FAMILY_QUOTA = 5L * 1024 * 1024 * 1024
    const val QUOTA_WARN_PERCENT = 80

    /** Что сервер принимает и с каким типом отдаёт. Остальное — как `application/octet-stream`. */
    val TYPES = setOf("image/jpeg", "image/webp", "image/png", "image/heic", "application/pdf")

    /** Самый большой файл для области: сейф — [VAULT_MAX], остальное — [PHOTO_MAX]. */
    fun maxBytes(scope: Scope): Long = if (scope.kind == ScopeKind.VAULT) VAULT_MAX else PHOTO_MAX

    /** Тип из заголовка `Content-Type` без параметров; незнакомый — octet-stream. */
    fun type(contentType: String?): String =
        contentType?.substringBefore(';')?.trim()?.lowercase()?.takeIf { it in TYPES } ?: "application/octet-stream"

    fun isId(text: String): Boolean = text.length == 32 && text.all(::isHex)

    /** Фото сжимает телефон (шаг 2.2а): большое — до [PHOTO_PX] по длинной стороне, миниатюра — до [THUMB_PX], JPEG. */
    const val PHOTO_PX = 1600
    const val THUMB_PX = 320
    const val JPEG_QUALITY = 85

    /** Размер картинки [width] × [height], вписанной в [max] по длинной стороне; меньшая не растягивается. */
    fun fit(width: Int, height: Int, max: Int): Pair<Int, Int> {
        val long = maxOf(width, height)
        if (long <= max || width <= 0 || height <= 0) return width to height
        return maxOf(1, (width.toLong() * max / long).toInt()) to maxOf(1, (height.toLong() * max / long).toInt())
    }

    internal fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f'
}
