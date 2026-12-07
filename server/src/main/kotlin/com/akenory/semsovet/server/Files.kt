package com.akenory.semsovet.server

import com.akenory.semsovet.core.sync.Ids
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.FilePaths
import com.akenory.semsovet.core.wire.FileRef
import com.akenory.semsovet.core.wire.FileRules
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.server.http.content.LocalPathContent
import io.ktor.server.request.header
import io.ktor.server.request.receive
import io.ktor.server.response.header
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import java.io.InputStream
import java.nio.file.Files as NioFiles
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.sql.Connection
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Папка файлов семьи на диске (architecture.md п. 4): `<dir>/<id>` — сам файл, `<dir>/.tmp` — недокачанные.
 * Кто и что видит — в таблице `file`; папка служба читает и пишет сама (`ReadWritePaths` в semsovet.service).
 */
class FileStore(val dir: Path) {
    private val temp: Path = dir.resolve(".tmp")

    init {
        NioFiles.createDirectories(temp)
    }

    fun path(id: String): Path = dir.resolve(id)

    fun newTemp(): Path = NioFiles.createTempFile(temp, "up", ".part")

    /**
     * Файлы без строки в базе (семью удалили, загрузка оборвалась) старше [age] — удалить. Свежие не трогаем:
     * файл кладётся на диск раньше, чем строка в базу.
     */
    fun sweep(known: (String) -> Boolean, age: Duration = Duration.ofHours(1)): Int {
        val before = Instant.now().minus(age)
        var deleted = 0
        NioFiles.list(dir).use { files ->
            files.filter { NioFiles.isRegularFile(it) && NioFiles.getLastModifiedTime(it).toInstant() < before }
                .filter { !FileRules.isId(it.fileName.toString()) || !known(it.fileName.toString()) }
                .forEach { if (NioFiles.deleteIfExists(it)) deleted++ }
        }
        NioFiles.list(temp).use { files ->
            files.filter { NioFiles.getLastModifiedTime(it).toInstant() < before }.forEach { if (NioFiles.deleteIfExists(it)) deleted++ }
        }
        return deleted
    }

    companion object {
        /** Для тестов и запуска из Gradle: временная папка. */
        fun temporary(): FileStore = FileStore(NioFiles.createTempDirectory("semsovet-files"))
    }
}

/** Строка `file`: чей файл и какой области. */
class StoredFile(val id: String, val family: String, val scope: String, val size: Long, val sha256: String, val type: String)

/**
 * Файлы семьи (шаг 2.2): загрузка с проверкой «может ли человек писать в эту область» и места семьи, отдача —
 * «видна ли ему область». Чужой или невидимый файл — 404, как несуществующий: по ответу не понять, что он есть.
 */
class FilesService(private val families: Families, val store: FileStore, private val quota: Long = FileRules.FAMILY_QUOTA) {
    /** Перед загрузкой: семья человека и сколько она уже заняла. Писать в область нельзя — 403. */
    fun prepare(c: Connection, personId: String, scope: Scope): Pair<String, Long> {
        val family = families.familyOf(c, personId) ?: throw Errors.noFamily()
        if (!families.access(c, family).canWrite(personId, scope)) throw Errors.forbidden("Сюда вам нельзя добавлять файлы")
        return family to used(c, family)
    }

    fun used(c: Connection, family: String): Long =
        c.queryOne("SELECT COALESCE(SUM(size), 0) FROM file WHERE family_id = ?", family) { it.getLong(1) } ?: 0

    /** Принять тело запроса: в папку через временный файл, с хэшем; больше [max] байт или места нет — ошибка. */
    fun receive(input: InputStream, max: Long, free: Long): Pair<Path, FileRef> {
        val tmp = store.newTemp()
        try {
            val digest = MessageDigest.getInstance("SHA-256")
            var size = 0L
            NioFiles.newOutputStream(tmp).use { out ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    size += n
                    if (size > max) throw Errors.fileTooLarge(max)
                    if (size > free) throw Errors.limit(quotaText())
                    digest.update(buffer, 0, n)
                    out.write(buffer, 0, n)
                }
            }
            if (size == 0L) throw Errors.badRequest("Файл пустой")
            val sha = digest.digest().joinToString("") { "%02x".format(it) }
            return tmp to FileRef(Ids.newId(), size, sha)
        } catch (e: Throwable) {
            NioFiles.deleteIfExists(tmp)
            throw e
        }
    }

    /** Файл принят: на место и строкой в базу (в той же транзакции, что и повторная проверка места). */
    fun commit(c: Connection, family: String, personId: String, scope: Scope, tmp: Path, ref: FileRef, type: String) {
        if (used(c, family) + ref.size > quota) {
            NioFiles.deleteIfExists(tmp)
            throw Errors.limit(quotaText())
        }
        NioFiles.move(tmp, store.path(ref.id), StandardCopyOption.ATOMIC_MOVE)
        c.update(
            "INSERT INTO file (id, family_id, scope, size, sha256, mime, created_by) VALUES (?, ?, ?, ?, ?, ?, ?)",
            ref.id, family, scope.key, ref.size, ref.sha256, type, personId,
        )
    }

    /** Файл для человека: есть, его семьи и область ему видна — иначе 404. */
    fun find(c: Connection, personId: String, id: String): StoredFile {
        if (!FileRules.isId(id)) throw Errors.fileNotFound()
        val file = c.queryOne("SELECT id, family_id, scope, size, sha256, mime FROM file WHERE id = ?", id) {
            StoredFile(it.getString(1), it.getString(2), it.getString(3), it.getLong(4), it.getString(5), it.getString(6))
        } ?: throw Errors.fileNotFound()
        val family = families.familyOf(c, personId)
        val scope = Scope.parse(file.scope)
        if (family != file.family || scope == null || !families.access(c, family).canSee(personId, scope)) throw Errors.fileNotFound()
        return file
    }

    fun quota(): Long = quota

    private fun quotaText() = "Место семьи на сервере закончилось (${quota / (1024 * 1024 * 1024)} ГБ). Удалите старые фото или файлы"
}

fun Route.files(s: Services) {
    post(FilePaths.FILES_PATH) {
        val device = call.device(s)
        val scope = call.request.queryParameters["scope"]?.let(Scope::parse) ?: throw Errors.badRequest("Не та область")
        val max = FileRules.maxBytes(scope)
        call.request.header(HttpHeaders.ContentLength)?.toLongOrNull()?.let { if (it > max) throw Errors.fileTooLarge(max) }
        val type = FileRules.type(call.request.header(HttpHeaders.ContentType))
        val (family, used) = s.database.tx { s.files.prepare(it, device.personId, scope) }
        val (tmp, ref) = withContext(Dispatchers.IO) {
            call.receive<InputStream>().use { s.files.receive(it, max, s.files.quota() - used) }
        }
        s.database.tx { s.files.commit(it, family, device.personId, scope, tmp, ref, type) }
        call.respond(ref)
    }

    get("${FilePaths.FILES_PATH}/{id}") {
        val device = call.device(s)
        val file = s.database.tx { s.files.find(it, device.personId, call.parameters["id"].orEmpty()) }
        // Файл не меняется никогда: новый — новый номер. Кэш телефона держит его сколько угодно.
        call.response.header(HttpHeaders.CacheControl, "private, max-age=31536000, immutable")
        call.response.header(HttpHeaders.ETag, "\"${file.sha256}\"")
        call.respond(LocalPathContent(s.files.store.path(file.id), ContentType.parse(file.type)))
    }
}
