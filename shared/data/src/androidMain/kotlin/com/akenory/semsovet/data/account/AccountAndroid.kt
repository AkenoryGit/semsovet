package com.akenory.semsovet.data.account

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.db.DatabaseFile
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.db.SemsovetDatabase
import com.akenory.semsovet.data.db.semsovetDatabase
import com.akenory.semsovet.data.net.SemsovetApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Строки под ключом Android Keystore в своём файле настроек [file] (как в Персоналке): AES-256-GCM, IV — в начале
 * шифра. Ключ не покидает защищённое хранилище телефона. Не расшифровалась (ключ стёрт вместе с блокировкой
 * экрана) — null, как будто её нет: человек входит заново.
 */
class KeystoreBox(context: Context, file: String) : SecretBox {
    private val prefs = context.applicationContext.getSharedPreferences(file, Context.MODE_PRIVATE)

    override fun read(name: String): String? {
        val stored = prefs.getString(name, null) ?: return null
        return runCatching {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(AES)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV))
            String(cipher.doFinal(bytes, IV, bytes.size - IV), Charsets.UTF_8)
        }.getOrNull()
    }

    override fun write(name: String, value: String?) {
        if (value == null) {
            prefs.edit().remove(name).commit()
            return
        }
        val cipher = Cipher.getInstance(AES)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val sealed = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        prefs.edit().putString(name, Base64.encodeToString(sealed, Base64.NO_WRAP)).commit()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generator.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build(),
        )
        return generator.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "semsovet-account"
        const val AES = "AES/GCM/NoPadding"
        const val IV = 12
    }
}

/** База `semsovet.db` в личной папке приложения; стирается вместе с журналом SQLite. */
class AndroidDatabaseFile(context: Context) : DatabaseFile {
    private val app = context.applicationContext

    override fun open(): SemsovetDatabase = semsovetDatabase(app)

    override fun delete() {
        app.deleteDatabase(SemsovetDatabase.FILE_NAME)
    }
}

/** Имя телефона для «Мои телефоны»: «Samsung SM-F976B». */
fun deviceName(): String {
    val maker = Build.MANUFACTURER.orEmpty().replaceFirstChar { it.uppercase() }
    val model = Build.MODEL.orEmpty()
    return if (model.startsWith(maker, ignoreCase = true)) model else "$maker $model".trim()
}

/**
 * Вход на Android: клиент Ktor на OkHttp, токен — под ключом Keystore, база — в папке приложения.
 * [versionName] — версия APK («0.1.42»), она уходит серверу в `X-Semsovet-Client`.
 */
fun androidSession(context: Context, versionName: String): Session {
    val client = ClientInfo(Platform.ANDROID, AppVersion.parse(versionName) ?: AppVersion.ZERO)
    val api = SemsovetApi(serverClient(), SemsovetApi.SERVER_URL, client)
    return Session(api, KeystoreBox(context, "semsovet-account"), PhoneData(AndroidDatabaseFile(context)), deviceName())
}

/**
 * Клиент Ktor для сервера: движок OkHttp (шаг 1.9а: `ktor-client-android` не умеет WebSocket), таймауты 15/30 с —
 * как в Персоналке; на сокет «есть новое» таймаут запроса не действует.
 */
internal fun serverClient(): HttpClient = HttpClient(OkHttp) {
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
    }
    install(WebSockets)
}
