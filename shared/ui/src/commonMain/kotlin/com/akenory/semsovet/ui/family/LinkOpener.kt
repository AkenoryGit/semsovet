package com.akenory.semsovet.ui.family

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import com.akenory.semsovet.core.family.FamilyLink
import com.akenory.semsovet.core.family.FamilyTexts
import com.akenory.semsovet.core.family.Links
import com.akenory.semsovet.core.family.Role
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.ui.components.InfoSheet
import com.akenory.semsovet.ui.components.LocalLinks
import com.akenory.semsovet.ui.components.LocalSheets
import kotlinx.coroutines.launch

/**
 * Пришла ссылка — отсканировали QR-код или открыли `semsovet://` со страницы приглашения (01-family п. 1.1–1.2,
 * шаг 1.8б). Что с ней делать, зависит от того, кто на телефоне:
 * - никто не вошёл: QR-код входа — войти; приглашение ребёнка — имя и в семью без почты; другое приглашение —
 *   войти по почте, ссылка подождёт и откроется после входа;
 * - вошёл, семьи нет — «куда зовут» и «Войти в семью»;
 * - уже в семье — объяснить, что вторую семью принять нельзя.
 */
@Composable
fun LinkOpener(session: Session) {
    val links = LocalLinks.current
    val sheets = LocalSheets.current
    val scope = rememberCoroutineScope()
    val text by links.link.collectAsState()
    val state by session.state.collectAsState()
    val family by session.family.state.collectAsState()
    val signedIn = state is SessionState.SignedIn
    LaunchedEffect(text, signedIn, family?.family?.id, family == null) {
        val link = text ?: return@LaunchedEffect
        val found = Links.find(link)
        if (found == null) {
            links.take()
            sheets.show { InfoSheet("Это не QR-код Семсовета", "Отсканируйте QR-код из приглашения или с экрана «Вход» на телефоне взрослого.") }
            return@LaunchedEffect
        }
        when (state) {
            is SessionState.UpdateRequired -> Unit
            SessionState.SignedOut -> when (found) {
                // Вход — не в этом эффекте: take() и сам вход меняют его ключи и отменили бы запрос на полпути.
                is FamilyLink.ChildLogin -> {
                    links.take()
                    scope.launch {
                        val result = session.qrLogin(found.code)
                        if (result is Outcome.Failed) sheets.show { InfoSheet("Не получилось войти", result.message) }
                    }
                }
                is FamilyLink.Invite -> when (val preview = session.family.preview(link)) {
                    is Outcome.Failed -> {
                        links.take()
                        sheets.show { InfoSheet("Приглашение не открылось", preview.message) }
                    }
                    is Outcome.Ok -> if (preview.value.preview.role == Role.CHILD) {
                        links.take()
                        sheets.show { ChildInviteSheet(session, preview.value) }
                    } else {
                        // Ссылка ждёт входа по почте: после него приглашение откроется само.
                        sheets.show {
                            InfoSheet(FamilyTexts.invitation(preview.value.preview), "Войдите по своей почте — после входа приглашение откроется само.")
                        }
                    }
                }
            }
            is SessionState.SignedIn -> {
                val current = family ?: return@LaunchedEffect
                links.take()
                when {
                    found is FamilyLink.ChildLogin -> sheets.show {
                        InfoSheet("Это код для входа", "Его сканируют на другом телефоне, на экране «Вход» → «Войти по QR-коду».")
                    }
                    current.family == null -> sheets.show {
                        JoinSheet(session, needsName = (state as SessionState.SignedIn).account.name.isBlank(), initial = link)
                    }
                    else -> sheets.show {
                        InfoSheet(
                            "Вы уже в семье «${current.family!!.name}»",
                            "Чтобы перейти в другую, сначала выйдите из этой: «Ещё» → «Семья» → «Настройки семьи».",
                        )
                    }
                }
            }
        }
    }
}
