package com.akenory.semsovet.data.account

import com.akenory.semsovet.core.wire.AppVersion
import com.akenory.semsovet.core.wire.ClientInfo
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.db.DatabaseFile
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.db.SemsovetDatabase
import com.akenory.semsovet.data.db.semsovetDatabase
import com.akenory.semsovet.data.net.SemsovetApi
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.websocket.WebSockets
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import platform.CoreFoundation.CFDictionaryAddValue
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFTypeRefVar
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSApplicationSupportDirectory
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSString
import platform.Foundation.NSUTF8StringEncoding
import platform.Foundation.NSUserDomainMask
import platform.Foundation.create
import platform.Foundation.dataUsingEncoding
import platform.Security.SecItemAdd
import platform.Security.SecItemCopyMatching
import platform.Security.SecItemDelete
import platform.Security.errSecSuccess
import platform.Security.kSecAttrAccessible
import platform.Security.kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly
import platform.Security.kSecAttrAccount
import platform.Security.kSecAttrService
import platform.Security.kSecClass
import platform.Security.kSecClassGenericPassword
import platform.Security.kSecMatchLimit
import platform.Security.kSecMatchLimitOne
import platform.Security.kSecReturnData
import platform.Security.kSecValueData
import platform.UIKit.UIDevice

/**
 * Строки в Связке ключей iPhone (как в Персоналке): служба [service], имя — ключ записи. Только на этом телефоне
 * (в копию iCloud и на другой iPhone не переносятся), доступны после первой разблокировки. Не прочиталась — null.
 */
@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
class KeychainBox(private val service: String) : SecretBox {
    override fun read(name: String): String? = memScoped {
        val query = query(name)
        CFDictionaryAddValue(query, kSecReturnData, kCFBooleanTrue)
        CFDictionaryAddValue(query, kSecMatchLimit, kSecMatchLimitOne)
        val result = alloc<CFTypeRefVar>()
        val status = SecItemCopyMatching(query, result.ptr)
        CFRelease(query)
        if (status != errSecSuccess) return null
        val data = CFBridgingRelease(result.value) as? NSData ?: return null
        NSString.create(data = data, encoding = NSUTF8StringEncoding)?.toString()
    }

    override fun write(name: String, value: String?) {
        val old = query(name)
        SecItemDelete(old)
        CFRelease(old)
        if (value == null) return
        val bytes = NSString.create(string = value).dataUsingEncoding(NSUTF8StringEncoding) ?: return
        val add = query(name)
        val data = CFBridgingRetain(bytes)
        CFDictionaryAddValue(add, kSecValueData, data)
        CFDictionaryAddValue(add, kSecAttrAccessible, kSecAttrAccessibleAfterFirstUnlockThisDeviceOnly)
        SecItemAdd(add, null)
        CFRelease(data)
        CFRelease(add)
    }

    private fun query(name: String): CFMutableDictionaryRef {
        val dict = CFDictionaryCreateMutable(null, 0, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)!!
        CFDictionaryAddValue(dict, kSecClass, kSecClassGenericPassword)
        val s = CFBridgingRetain(NSString.create(string = service))
        val a = CFBridgingRetain(NSString.create(string = name))
        CFDictionaryAddValue(dict, kSecAttrService, s)
        CFDictionaryAddValue(dict, kSecAttrAccount, a)
        CFRelease(s)
        CFRelease(a)
        return dict
    }
}

/** База `semsovet.db` в папке Application Support приложения; стирается вместе с журналом SQLite. */
@OptIn(ExperimentalForeignApi::class)
class IosDatabaseFile : DatabaseFile {
    private val folder: String by lazy {
        NSFileManager.defaultManager.URLForDirectory(NSApplicationSupportDirectory, NSUserDomainMask, null, true, null)?.path
            ?: error("Нет папки Application Support")
    }

    override fun open(): SemsovetDatabase = semsovetDatabase(folder)

    override fun delete() {
        val base = "$folder/${SemsovetDatabase.FILE_NAME}"
        for (suffix in listOf("", "-wal", "-shm", "-journal")) {
            NSFileManager.defaultManager.removeItemAtPath(base + suffix, null)
        }
    }
}

/** Имя телефона для «Мои телефоны»: «iPhone · iOS 26.1» (имя, данное хозяином, iOS 16+ не отдаёт). */
fun deviceName(): String {
    val device = UIDevice.currentDevice
    return "${device.model} · iOS ${device.systemVersion}"
}

/** Версия для `X-Semsovet-Client`: «0.1.28» — версия из Info.plist и номер сборки ([AppVersion.ios]). */
fun bundleVersion(): AppVersion {
    val info = NSBundle.mainBundle.infoDictionary
    return AppVersion.ios(info?.get("CFBundleShortVersionString") as? String, info?.get("CFBundleVersion") as? String)
}

/** Вход на iPhone: клиент Ktor на NSURLSession, токен — в Связке ключей, база — в Application Support. */
fun iosSession(): Session {
    val api = SemsovetApi(serverClient(), SemsovetApi.SERVER_URL, ClientInfo(Platform.IOS, bundleVersion()))
    return Session(api, KeychainBox("semsovet-account"), PhoneData(IosDatabaseFile()), deviceName())
}

/** Клиент Ktor для сервера: движок Darwin (NSURLSession), таймауты 15/30 с — как на Android. */
internal fun serverClient(): HttpClient = HttpClient(Darwin) {
    install(HttpTimeout) {
        connectTimeoutMillis = 15_000
        requestTimeoutMillis = 30_000
    }
    install(WebSockets)
}
