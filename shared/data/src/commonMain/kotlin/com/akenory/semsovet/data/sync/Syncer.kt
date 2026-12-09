package com.akenory.semsovet.data.sync

import com.akenory.semsovet.core.sync.Change
import com.akenory.semsovet.core.sync.PullPage
import com.akenory.semsovet.core.sync.PushResult
import com.akenory.semsovet.core.sync.Scope
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.WireChange
import com.akenory.semsovet.core.notify.Notice
import com.akenory.semsovet.data.notify.NoticeWatcher
import com.akenory.semsovet.data.account.Outcome
import com.akenory.semsovet.data.account.Session
import com.akenory.semsovet.data.account.SessionState
import com.akenory.semsovet.data.net.ApiError
import com.akenory.semsovet.data.net.SemsovetApi
import kotlin.time.Clock
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Обмен не удался: [code] — из ответа сервера (`ErrorCodes`) или `offline`. */
class SyncFailed(val code: String, message: String) : Exception(message)

/**
 * [SyncServer] по сети (шаг 1.9а): запросы вошедшего через [Session] — 401 стирает данные и ведёт ко входу,
 * 426 — «Обновите Семсовет». [familyVersion] — версия состава семьи из последней выдачи.
 */
class NetSyncServer(private val session: Session) : SyncServer {
    var familyVersion: Long? = null
        private set

    override suspend fun push(changes: List<Change>): PushResult =
        call { api, token -> api.push(token, changes.map(WireChange::of)) }.result()

    override suspend fun pull(since: Long, limit: Int): PullPage {
        val response = call { api, token -> api.pull(token, since, limit) }
        familyVersion = response.familyVersion
        return response.page()
    }

    override suspend fun backfill(scope: Scope): List<Change> =
        call { api, token -> api.scope(token, scope.key) }.changes.mapNotNull { it.change() }

    private suspend fun <T> call(block: suspend (SemsovetApi, String) -> T): T = when (val result = session.authorized(block)) {
        is Outcome.Ok -> result.value
        is Outcome.Failed -> throw SyncFailed(result.code, result.message)
    }
}

/** Что с обменом сейчас — для строки «Нет связи» на экранах (шаг 1.9а). */
enum class SyncStatus {
    /** Не вошли, не в семье или приложение свёрнуто. */
    IDLE,

    /** Идёт обмен. */
    SYNCING,

    /** Всё отправлено и получено. */
    DONE,

    /** Нет связи с сервером: правки ждут в очереди, телефон пробует снова. */
    OFFLINE,

    /** Сервер ответил ошибкой: пробуем снова позже. */
    FAILED,
}

/**
 * Обмен телефона, пока приложение открыто (architecture.md п. 3.4, шаг 1.9а). Вошли и в семье — [PhoneSync]:
 * сразу, после своих правок (с паузой [DEBOUNCE_MS], чтобы сто нажатий ушли одной отправкой), по «есть новое»
 * из `/sync/live` и раз в [POLL_MS] — если сокет оборвался молча. Нет связи — снова через [RETRY_MS], дальше вдвое,
 * до [RETRY_MAX_MS]. Изменилась версия семьи — перечитать `/family`. Сменился человек или семья — всё заново:
 * данные прежних стёрты (`FamilyRepo`, `Session`).
 *
 * Приложение свёрнуто — [stop]: сокет закрывается, а будит телефон тихий пуш ([onPush], шаги 1.9б–1.9в); токен пушей
 * обмен сам сообщает серверу (`Session.registerPush`).
 */
class Syncer(
    private val session: Session,
    private val scope: CoroutineScope,
    /** Показать уведомления о новом (шаг 1.9г): Android — `NotificationManager`, iPhone — `UNUserNotificationCenter`. */
    private val onNotices: (List<Notice>) -> Unit = {},
) {
    // Состояние обмена живёт в сессии: экраны читают его оттуда (строка «Нет связи» в «Покупках», шаг 3.3).
    private val _status = session.syncFlow
    val status: StateFlow<SyncStatus> = _status.asStateFlow()

    private val wake = Channel<Unit>(Channel.CONFLATED)
    private var job: Job? = null

    /** Приложение на экране. Повторный вызов ничего не меняет. */
    fun start() {
        if (job?.isActive == true) return
        job = scope.launch { run() }
    }

    /** Приложение свёрнуто. */
    fun stop() {
        job?.cancel()
        job = null
        _status.value = SyncStatus.IDLE
    }

    /** Один обмен, когда окна нет (отметка в виджете, шаг 3.4); не вошли или не вышло — `false`. */
    suspend fun syncOnce(): Boolean =
        if (session.state.value !is SessionState.SignedIn) false else runCatching { once(session.store()) }.getOrDefault(false)

    /**
     * Тихий пуш «в семье есть новое» (шаг 1.9в): приложение открыто — обычный обмен (он уже идёт по «есть новое»),
     * свёрнуто — один обмен сразу. `false` — не вошли или не вышло.
     */
    suspend fun onPush(): Boolean {
        if (job?.isActive == true) {
            nudge()
            return true
        }
        return syncOnce()
    }

    /** Обменяться поскорее: свои правки, «есть новое», вернулась сеть. */
    fun nudge() {
        wake.trySend(Unit)
    }

    private suspend fun run() {
        combine(session.state, session.family.state) { state, family ->
            val account = (state as? SessionState.SignedIn)?.account ?: return@combine null
            // Семья неизвестна (только что вошли, нет связи) — обмен всё равно пробует: сервер знает лучше.
            if (family != null && family.family == null) null else "${account.personId}/${family?.family?.id}"
        }.distinctUntilChanged().collectLatest { who ->
            if (who == null) {
                _status.value = SyncStatus.IDLE
                return@collectLatest
            }
            loop()
        }
    }

    private suspend fun loop() = coroutineScope {
        val store = session.store()
        launch { store.observePending().collect { if (it > 0) nudge() } }
        launch { listen() }
        // Токен пушей (шаг 1.9в): серверу — как только он есть; без связи — снова через [RETRY_MAX_MS].
        launch { session.pushToken.filterNotNull().collectLatest { while (!session.registerPush()) delay(RETRY_MAX_MS) } }
        var retry = RETRY_MS
        while (true) {
            val ok = once(store)
            val wait = if (ok) POLL_MS else retry
            retry = if (ok) RETRY_MS else minOf(retry * 2, RETRY_MAX_MS)
            withTimeoutOrNull(wait) { wake.receive() }
            delay(DEBOUNCE_MS)
        }
    }

    /** Один обмен; `false` — не удался, пробовать позже. */
    private suspend fun once(store: LocalStore): Boolean {
        _status.value = SyncStatus.SYNCING
        val server = NetSyncServer(session)
        return try {
            PhoneSync(store, server).sync()
            val version = server.familyVersion
            if (version != null && version != session.family.state.value?.family?.version) session.family.refresh()
            _status.value = SyncStatus.DONE
            notices()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: SyncFailed) {
            _status.value = if (e.code == ApiError.OFFLINE) SyncStatus.OFFLINE else SyncStatus.FAILED
            false
        } catch (e: Exception) {
            // База закрылась на полпути: человек вышел или сменил семью — цикл перезапустится сам.
            _status.value = SyncStatus.FAILED
            false
        }
    }

    /**
     * Уведомления о новом (шаг 1.9г): что пришло, телефон запоминает после каждого обмена, а показывает — только когда
     * приложение свёрнуто (обмен по пушу или из виджета): в открытом приложении новое и так на экране.
     */
    private suspend fun notices() {
        val notices = try {
            NoticeWatcher(session).check(Clock.System.now().toEpochMilliseconds())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return
        }
        if (notices.isNotEmpty() && job?.isActive != true) onNotices(notices)
    }

    /**
     * `/sync/live`: подключились и каждое «есть новое» — обмен. Оборвался — подключиться снова с паузой; пауза
     * снова короткая, только если сокет прожил дольше минуты (иначе сервер, который сразу закрывает, гонял бы обмен).
     */
    private suspend fun listen() {
        var retry = RETRY_MS
        while (true) {
            val opened = TimeSource.Monotonic.markNow()
            val result = session.authorized { api, token -> api.live(token) { nudge() } }
            if (result is Outcome.Failed && result.code == ErrorCodes.UNAUTHORIZED) return
            if (opened.elapsedNow().inWholeMilliseconds > RETRY_MAX_MS) retry = RETRY_MS
            delay(retry)
            retry = minOf(retry * 2, RETRY_MAX_MS)
        }
    }

    companion object {
        const val DEBOUNCE_MS = 300L
        const val POLL_MS = 5 * 60_000L
        const val RETRY_MS = 2_000L
        const val RETRY_MAX_MS = 60_000L
    }
}
