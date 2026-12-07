package com.akenory.semsovet.core.account

import com.akenory.semsovet.core.format.Dates
import com.akenory.semsovet.core.format.Plural
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.Platform
import kotlinx.datetime.TimeZone

/**
 * «Мои телефоны» (01-family п. 1.1): подписи строк. Сервер отмечает «на связи» не чаще раза в час
 * (`server/README.md`), поэтому точнее часа время не показываем.
 */
object DeviceTexts {
    private const val HOUR_MILLIS = 3_600_000L

    /** «Android», «iPhone». */
    fun platform(platform: Platform): String = when (platform) {
        Platform.ANDROID -> "Android"
        Platform.IOS -> "iPhone"
    }

    /**
     * Когда телефон был на связи: меньше часа назад — «на связи в последний час», дальше — «был на связи вчера»,
     * «был на связи вт 22.12», «был на связи 22.12.2025». [now] — часы этого телефона, [zone] — его пояс.
     */
    fun seen(lastSeenAt: Long, now: Long, zone: TimeZone): String =
        if (now - lastSeenAt < HOUR_MILLIS) {
            "на связи в последний час"
        } else {
            "был на связи ${Dates.past(Dates.day(lastSeenAt, zone), Dates.day(now, zone))}"
        }

    /** Строка под именем телефона: «Этот телефон» или «Android · был на связи вчера». */
    fun subtitle(device: DeviceInfo, now: Long, zone: TimeZone): String =
        if (device.current) "Этот телефон" else "${platform(device.platform)} · ${seen(device.lastSeenAt, now, zone)}"

    /** «1 телефон», «2 телефона», «5 телефонов». */
    fun count(n: Int): String = Plural.count(n, "телефон", "телефона", "телефонов")
}
