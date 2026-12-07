package com.akenory.semsovet.core.account

import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.Platform
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class DevicesTest {
    private val hour = 3_600_000L
    private val day = 24 * hour

    /** 22.12.2026 10:00 UTC — в Тюмени 15:00, вторник. */
    private val now = 1_797_933_600_000L
    private val tyumen = TimeZone.of("Asia/Yekaterinburg")

    private fun device(lastSeen: Long, current: Boolean = false, platform: Platform = Platform.ANDROID) =
        DeviceInfo(id = 1, name = "Samsung SM-F976B", platform = platform, signedInAt = lastSeen, lastSeenAt = lastSeen, current = current)

    @Test
    fun seenWithinHourIsNow() {
        assertEquals("на связи в последний час", DeviceTexts.seen(now - 59 * 60_000, now, tyumen))
        // Часы телефона отстают от сервера.
        assertEquals("на связи в последний час", DeviceTexts.seen(now + 5 * 60_000, now, tyumen))
    }

    @Test
    fun seenByDays() {
        assertEquals("был на связи сегодня", DeviceTexts.seen(now - 2 * hour, now, tyumen))
        assertEquals("был на связи вчера", DeviceTexts.seen(now - day, now, tyumen))
        assertEquals("был на связи пт 18.12", DeviceTexts.seen(now - 4 * day, now, tyumen))
        assertEquals("был на связи 22.12.2025", DeviceTexts.seen(now - 365 * day, now, tyumen))
    }

    @Test
    fun seenUsesPhoneZone() {
        // 22.12 в 00:30 по Тюмени: по UTC это ещё 21.12, а для человека — уже сегодня.
        val tyumenMidnight = now - 14 * hour - 30 * 60_000
        assertEquals("был на связи сегодня", DeviceTexts.seen(tyumenMidnight, now, tyumen))
        assertEquals("был на связи вчера", DeviceTexts.seen(tyumenMidnight, now, TimeZone.UTC))
    }

    @Test
    fun subtitles() {
        assertEquals("Этот телефон", DeviceTexts.subtitle(device(now - 3 * day, current = true), now, tyumen))
        assertEquals("Android · был на связи вчера", DeviceTexts.subtitle(device(now - day), now, tyumen))
        assertEquals("iPhone · на связи в последний час", DeviceTexts.subtitle(device(now, platform = Platform.IOS), now, tyumen))
    }

    @Test
    fun counts() {
        assertEquals("1 телефон", DeviceTexts.count(1))
        assertEquals("2 телефона", DeviceTexts.count(2))
        assertEquals("5 телефонов", DeviceTexts.count(5))
    }

    @Test
    fun loginTexts() {
        assertEquals("Код действует 10 минут.", LoginTexts.validFor(10))
        assertEquals("Код действует 1 минуту.", LoginTexts.validFor(1))
        assertEquals("Отправить снова через 0:42", LoginTexts.resend(42))
        assertEquals("Отправить снова", LoginTexts.resend(0))
    }
}
