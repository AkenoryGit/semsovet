package com.akenory.semsovet.core.family

import com.akenory.semsovet.core.wire.FamilyInfo
import com.akenory.semsovet.core.wire.InvitePreview
import com.akenory.semsovet.core.wire.MemberInfo
import com.akenory.semsovet.core.wire.PendingInvite
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class FamilyTextsTest {
    /** 22.12.2026 10:00 UTC — вторник. */
    private val now = 1_797_933_600_000L
    private val day = 24 * 3_600_000L
    private val zone = TimeZone.of("Asia/Yekaterinburg")

    private val pasha = MemberInfo("p1", "Паша", Role.ADULT, hasApp = true, joinedAt = 0)
    private val anya = MemberInfo("p2", "Аня", Role.ADULT, hasApp = true, joinedAt = 1)
    private val tema = MemberInfo("p3", "Тёма", Role.CHILD, hasApp = false, joinedAt = 2)
    private val nina = MemberInfo("p4", "Нина", Role.RELATIVE, hasApp = true, joinedAt = 3)
    private val family = FamilyInfo("f1", "Семья Ивановых", ownerId = "p1", version = 1, members = listOf(pasha, anya, tema, nina))

    @Test
    fun memberSubtitles() {
        assertEquals("Вы · взрослый, владелец", FamilyTexts.memberSubtitle(pasha, "p1", "p1", zone))
        assertEquals("Взрослый", FamilyTexts.memberSubtitle(anya, "p1", "p1", zone))
        assertEquals("Взрослый, владелец", FamilyTexts.memberSubtitle(pasha, "p2", "p1", zone))
        assertEquals("Ребёнок · без своего телефона", FamilyTexts.memberSubtitle(tema, "p1", "p1", zone))
        assertEquals("Родственник · подарки и доступные машины", FamilyTexts.memberSubtitle(nina, "p1", "p1", zone))
        assertEquals("Вы · родственник · подарки и доступные машины", FamilyTexts.memberSubtitle(nina, "p4", "p1", zone))
        assertEquals("Вышел из семьи", FamilyTexts.memberSubtitle(anya.copy(left = true), "p1", "p1", zone))
        assertEquals("Взрослый · удалится 29.12", FamilyTexts.memberSubtitle(anya.copy(deleteAt = now + 7 * day), "p1", "p1", zone))
    }

    @Test
    fun summaryCountsOnlyThoseWhoStayed() {
        assertEquals("Семья Ивановых · 4 человека", FamilyTexts.summary(family))
        val small = family.copy(members = listOf(pasha, anya.copy(left = true)))
        assertEquals("Семья Ивановых · 1 человек", FamilyTexts.summary(small))
        val big = family.copy(members = List(5) { pasha.copy(id = "p$it") })
        assertEquals("Семья Ивановых · 5 человек", FamilyTexts.summary(big))
    }

    @Test
    fun inviteRows() {
        val plain = PendingInvite(1, Role.RELATIVE, createdBy = "p1", expiresAt = now + 5 * day)
        assertEquals("Родственник" to "до вс 27.12", FamilyTexts.inviteRow(plain, family.members, zone))
        val profile = PendingInvite(2, Role.CHILD, createdBy = "p1", expiresAt = now + 5 * day, personId = "p3")
        assertEquals("Тёма" to "Ребёнок · до вс 27.12", FamilyTexts.inviteRow(profile, family.members, zone))
        assertEquals("Приглашение для родственника", FamilyTexts.inviteTitle(Role.RELATIVE))
    }

    @Test
    fun invitationNamesTheFamily() {
        val preview = InvitePreview("Семья Ивановых", "Паша", Role.ADULT)
        assertEquals("Паша зовёт вас в «Семью Ивановых»", FamilyTexts.invitation(preview))
        assertEquals("Роль — взрослый.", FamilyTexts.invitationDetails(preview))
        assertEquals("в семью «Ивановы»", FamilyTexts.into("Ивановы"))
        val profile = InvitePreview("Семья Ивановых", "Аня", Role.CHILD, personName = "Тёма")
        assertEquals("Роль — ребёнок. Профиль «Тёма» станет вашим, с его желаниями.", FamilyTexts.invitationDetails(profile))
    }

    @Test
    fun deleteFamilyWarningNamesEveryone() {
        assertEquals("Аня, Тёма и Нина останутся без семьи", FamilyTexts.deleteFamilyWarning(family, "p1"))
        assertEquals("Аня останется без семьи", FamilyTexts.deleteFamilyWarning(family.copy(members = listOf(pasha, anya)), "p1"))
        assertNull(FamilyTexts.deleteFamilyWarning(family.copy(members = listOf(pasha, anya.copy(left = true))), "p1"))
        assertEquals("Аккаунт удалится 29.12", FamilyTexts.accountDeletes(now + 7 * day, zone))
    }
}
