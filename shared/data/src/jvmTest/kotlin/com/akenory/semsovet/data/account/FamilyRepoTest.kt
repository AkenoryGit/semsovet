package com.akenory.semsovet.data.account

import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.FamilyState
import com.akenory.semsovet.data.net.FakeServer
import com.akenory.semsovet.data.net.MemoryDatabaseFile
import com.akenory.semsovet.data.net.lastInviteLink
import com.akenory.semsovet.data.net.phone
import com.akenory.semsovet.data.net.signedInBox
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** Семья на телефоне (шаг 1.8а) против сервера в памяти: состав, приглашения, выход и стирание данных. */
class FamilyRepoTest {
    private val server = FakeServer()

    private fun <T> Outcome<T>.ok(): T = assertIs<Outcome.Ok<T>>(this).value

    private suspend fun signedIn(email: String, file: MemoryDatabaseFile = MemoryDatabaseFile()): Session =
        server.phone(box = server.signedInBox(email), file = file).also { it.family.refresh().ok() }

    @Test
    fun newPersonHasNoFamilyAndCreatesOne() = runTest {
        val pasha = signedIn("pasha@example.com")
        assertNull(pasha.family.state.value!!.family)

        val state = pasha.family.create("  Семья   Ивановых ", "Паша").ok()

        val family = assertNotNull(state.family)
        assertEquals("Семья Ивановых", family.name)
        assertEquals(state.account.personId, family.ownerId)
        assertEquals("Паша", (pasha.state.value as SessionState.SignedIn).account.name)
    }

    @Test
    fun blankNamesAreNotSent() = runTest {
        val pasha = signedIn("pasha@example.com")
        val before = server.requests.size

        assertEquals(Outcome.Failed(Session.FORM, FamilyRepo.NAME_WRONG), pasha.family.create("Семья", "  "))
        assertEquals(Outcome.Failed(Session.FORM, FamilyRepo.FAMILY_NAME_WRONG), pasha.family.create("", "Паша"))
        assertEquals(before, server.requests.size)
    }

    @Test
    fun invitedAdultSeesWhereAndJoins() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        val created = pasha.family.invite(Role.ADULT).ok()
        assertEquals(1, created.state.family!!.invites.size)

        val anya = signedIn("anya@example.com")
        assertEquals(Outcome.Failed(Session.FORM, FamilyRepo.LINK_WRONG), anya.family.preview("Приходи в гости"))
        // Вставили сообщение целиком.
        val invitation = anya.family.preview("Паша зовёт вас в Семсовет: " + created.link.removePrefix("https://")).ok()
        assertEquals("Семья Ивановых", invitation.preview.familyName)
        assertEquals("Паша", invitation.preview.invitedBy)

        assertEquals(Outcome.Failed(Session.FORM, FamilyRepo.NAME_WRONG), anya.family.join(invitation.code, ""))
        val joined = anya.family.join(invitation.code, "Аня").ok()

        assertEquals(listOf("Паша", "Аня"), joined.family!!.members.map { it.name })
        assertTrue(pasha.family.refresh().ok().family!!.invites.isEmpty(), "принятое приглашение больше не ждёт ответа")
    }

    @Test
    fun cancelledInviteIsGone() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        val created = pasha.family.invite(Role.RELATIVE).ok()

        pasha.family.cancelInvite(created.state.family!!.invites.single().id).ok()

        val anya = signedIn("anya@example.com")
        val gone = assertIs<Outcome.Failed>(anya.family.preview(created.link))
        assertEquals(ErrorCodes.INVITE_NOT_FOUND, gone.code)
    }

    @Test
    fun childJoinsWithoutEmailAndByQr() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        val link = pasha.family.invite(Role.CHILD).ok().link

        val tema = server.phone()
        val code = link.substringAfterLast('/')
        val account = tema.inviteLogin(code, "Тёма").ok()
        assertNull(account.email)
        assertEquals("Тёма", tema.family.refresh().ok().family!!.members.last().name)

        // Бабушка без телефона: профиль, потом вход на её телефоне по QR-коду.
        val state = pasha.family.addProfile("Нина", Role.RELATIVE).ok()
        val nina = state.family!!.members.single { it.name == "Нина" }
        val qr = pasha.family.childLogin(nina.id).ok()
        val grandma = server.phone()
        assertEquals(nina.id, grandma.qrLogin(qr.link.substringAfterLast('/')).ok().personId)
        assertIs<Outcome.Failed>(server.phone().qrLogin(qr.link.substringAfterLast('/')), "код одноразовый")
    }

    @Test
    fun removedPersonLosesFamilyDataOnTheirPhone() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        pasha.family.invite(Role.ADULT).ok()
        val file = MemoryDatabaseFile()
        val anya = signedIn("anya@example.com", file)
        anya.family.join(server.lastInviteLink().substringAfterLast('/'), "Аня").ok()
        val anyaId = anya.family.state.value!!.account.personId
        val wipes = file.wipes

        pasha.family.remove(anyaId).ok()
        val after = anya.family.refresh().ok()

        assertNull(after.family)
        assertEquals("Вас удалили из семьи «Семья Ивановых»", after.notice)
        assertNotEquals(anyaId, after.account.personId, "у вышедшего новый id")
        assertTrue(file.wipes > wipes, "данные прежней семьи стёрты")
        assertTrue(pasha.family.state.value!!.family!!.members.single { it.id == anyaId }.left)
    }

    @Test
    fun deletedFamilyIsWipedEverywhere() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        pasha.family.invite(Role.ADULT).ok()
        val file = MemoryDatabaseFile()
        val anya = signedIn("anya@example.com", file)
        anya.family.join(server.lastInviteLink().substringAfterLast('/'), "Аня").ok()
        val wipes = file.wipes

        assertIs<Outcome.Failed>(anya.family.delete(), "удалить семью может только владелец")
        pasha.family.delete().ok()
        val after: FamilyState = anya.family.refresh().ok()

        assertNull(after.family)
        assertEquals("Семью «Семья Ивановых» удалил владелец", after.notice)
        assertTrue(file.wipes > wipes)
    }

    @Test
    fun leavingGivesCleanSlateAndOwnerCannotLeave() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()
        assertIs<Outcome.Failed>(pasha.family.leave())
        pasha.family.invite(Role.ADULT).ok()
        val anya = signedIn("anya@example.com")
        anya.family.join(server.lastInviteLink().substringAfterLast('/'), "Аня").ok()

        val left = anya.family.leave().ok()

        assertNull(left.family)
        assertNull(left.notice)
        assertEquals((anya.state.value as SessionState.SignedIn).account.personId, left.account.personId)
    }

    @Test
    fun accountDeletionCanBeUndone() = runTest {
        val pasha = signedIn("pasha@example.com")
        pasha.family.create("Семья Ивановых", "Паша").ok()

        val deleting = pasha.family.deleteAccount().ok()
        assertNotNull(deleting.account.deleteAt)
        assertNotNull((pasha.state.value as SessionState.SignedIn).account.deleteAt)

        assertNull(pasha.family.restoreAccount().ok().account.deleteAt)
    }

    @Test
    fun familyIsKnownWithoutNetworkAndForgottenOnLogout() = runTest {
        val box = server.signedInBox("pasha@example.com")
        val pasha = server.phone(box = box)
        pasha.family.refresh().ok()
        pasha.family.create("Семья Ивановых", "Паша").ok()

        server.offline = true
        val again = server.phone(box = box)
        assertEquals("Семья Ивановых", again.family.state.value!!.family!!.name)

        again.logout()
        assertNull(again.family.state.value)
        assertNull(box.read(Session.FAMILY))
    }
}
