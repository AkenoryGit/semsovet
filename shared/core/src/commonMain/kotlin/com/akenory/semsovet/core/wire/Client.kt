package com.akenory.semsovet.core.wire

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Платформа телефона. */
@Serializable
enum class Platform(val wire: String) {
    @SerialName("android")
    ANDROID("android"),

    @SerialName("ios")
    IOS("ios"),
    ;

    companion object {
        fun of(text: String): Platform? = entries.firstOrNull { it.wire == text }
    }
}

/** Версия приложения «0.1.42»: по ней сервер отвечает старому приложению «Обновите Семсовет» (architecture.md п. 6). */
data class AppVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AppVersion> {
    override fun compareTo(other: AppVersion): Int =
        compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString() = "$major.$minor.$patch"

    companion object {
        val ZERO = AppVersion(0, 0, 0)
        private val PATTERN = Regex("""^(\d{1,6})\.(\d{1,6})\.(\d{1,6})(?:[-+].*)?$""")

        /** «0.1.42», «0.1.42-debug», «0.1.0+28» → версия (хвост после «-» или «+» не сравнивается); другое — null. */
        fun parse(text: String): AppVersion? = PATTERN.matchEntire(text.trim())?.destructured?.let { (a, b, c) ->
            AppVersion(a.toInt(), b.toInt(), c.toInt())
        }

        /**
         * Версия iPhone для заголовка (шаг 1.7а): `MARKETING_VERSION` («0.1.0», CFBundleShortVersionString) от сборки
         * к сборке не растёт, поэтому третье число — номер сборки (CFBundleVersion «28»): «0.1.28». Так
         * `SEMSOVET_MIN_IOS` отсекает старые сборки TestFlight, как `SEMSOVET_MIN_ANDROID` — старые APK.
         */
        fun ios(shortVersion: String?, build: String?): AppVersion {
            val base = shortVersion?.let(::parse) ?: ZERO
            val number = build?.trim()?.toIntOrNull()?.takeIf { it >= 0 } ?: return base
            return AppVersion(base.major, base.minor, number)
        }
    }
}

/** Кто спрашивает: платформа и версия приложения из заголовка [HEADER] — «android/0.1.42». */
data class ClientInfo(val platform: Platform, val version: AppVersion) {
    /** Значение заголовка [HEADER]. */
    fun header(): String = "${platform.wire}/$version"

    companion object {
        /** Заголовок каждого запроса телефона к серверу. */
        const val HEADER = "X-Semsovet-Client"

        fun parse(header: String?): ClientInfo? {
            val parts = header?.trim()?.split('/') ?: return null
            if (parts.size != 2) return null
            val platform = Platform.of(parts[0].lowercase()) ?: return null
            val version = AppVersion.parse(parts[1]) ?: return null
            return ClientInfo(platform, version)
        }
    }
}
