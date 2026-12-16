package com.akenory.semsovet.data.account

import com.akenory.semsovet.core.wire.*
import com.akenory.semsovet.core.account.Emails
import com.akenory.semsovet.core.account.LoginCodes
import com.akenory.semsovet.core.account.LoginTexts
import com.akenory.semsovet.core.family.FamilyRules
import com.akenory.semsovet.core.wire.Account
import com.akenory.semsovet.core.wire.DeviceInfo
import com.akenory.semsovet.core.wire.ErrorCodes
import com.akenory.semsovet.core.wire.LoginResponse
import com.akenory.semsovet.core.wire.WireJson
import com.akenory.semsovet.data.sync.SyncStatus
import com.akenory.semsovet.data.db.PhoneData
import com.akenory.semsovet.data.gifts.GiftsRepo
import com.akenory.semsovet.data.menu.MenuRepo
import com.akenory.semsovet.data.shop.ShopRepo
import com.akenory.semsovet.data.files.PhotosRepo
import com.akenory.semsovet.data.net.ApiError
import com.akenory.semsovet.data.net.SemsovetApi
import com.akenory.semsovet.data.sync.LocalStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Что показывает приложение: вход, свои экраны или «Обновите Семсовет». */
sealed interface SessionState {
    data object SignedOut : SessionState

    data class SignedIn(val account: Account) : SessionState

    /** Сервер не принимает эту версию (426): [message] — его текст, «Обновите Семсовет до версии 0.1.42 или новее». */
    data class UpdateRequired(val message: String) : SessionState
}

/** Ответ действия: данные или ошибка с текстом для показа как есть. */
sealed interface Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>

    /** [code] — `ErrorCodes`, [ApiError.OFFLINE] или [Session.FORM]; [retryAfter] — секунды до новой попытки. */
    data class Failed(val code: String, val message: String, val retryAfter: Int? = null) : Outcome<Nothing>
}

/** Код ушёл на [email] (уже приведённую к ключу входа): следующий — через [resendSeconds], этот живёт [validMinutes]. */
data class CodeRequested(val email: String, val resendSeconds: Int, val validMinutes: Int)

/**
 * Вход на этом телефоне (01-family п. 1.1, шаг 1.7а): почта → код из письма → токен в [box]. Токен и профиль
 * вошедшего лежат в защищённом хранилище, данные семьи — в базе [data].
 *
 * Любой ответ сервера `unauthorized` (вышли с другого телефона из «Мои телефоны», токен не действует) стирает
 * базу и токен и возвращает ко входу; `update_required` (426) показывает «Обновите Семсовет». Без связи телефон
 * остаётся в том состоянии, в каком был: вошедший работает со своими данными.
 *
 * @param deviceName имя телефона для «Мои телефоны»: «Samsung SM-F976B», «iPhone · iOS 26.1».
 */
class Session(
    private val api: SemsovetApi,
    private val box: SecretBox,
    private val data: PhoneData,
    private val deviceName: String,
) {
    private val _state = MutableStateFlow(initial())

    val state: StateFlow<SessionState> = _state.asStateFlow()

    /** Семья вошедшего (шаг 1.8а): состав, приглашения, выход и удаление. */
    val family: FamilyRepo = FamilyRepo(this, box)

    fun readTabs(person: String) = box.read("tabs-$person")
    fun writeTabs(person: String, value: String?) = box.write("tabs-$person", value)

    private val _reminders = MutableStateFlow(box.read(REMINDERS) != OFF)

    /** Напоминания о поводах на этом телефоне (шаг 2.9): включены, пока их не выключили в «Ещё». */
    val reminders: StateFlow<Boolean> = _reminders.asStateFlow()

    fun setReminders(on: Boolean) {
        box.write(REMINDERS, if (on) null else OFF)
        _reminders.value = on
    }

    internal val syncFlow = MutableStateFlow(SyncStatus.IDLE)

    /** Что с обменом сейчас (`Syncer`): «Нет связи» — правки ждут и уйдут сами. */
    val syncStatus: StateFlow<SyncStatus> = syncFlow.asStateFlow()

    /** Для проверок экранов: обмен в тестах не запущен. */
    fun reportSync(status: SyncStatus) {
        syncFlow.value = status
    }

    private val _screenOn = MutableStateFlow(box.read(SCREEN_ON) != OFF)

    /** «Экран не гаснет», пока открыты «Покупки» (03-shopping п. 3.4): на этом телефоне, включено по умолчанию. */
    val screenOn: StateFlow<Boolean> = _screenOn.asStateFlow()

    fun setScreenOn(on: Boolean) {
        box.write(SCREEN_ON, if (on) null else OFF)
        _screenOn.value = on
    }

    private val _shopDots = MutableStateFlow(box.read(SHOP_DOTS) != OFF)

    /** Точки «кто добавил» на плитках (03-shopping п. 3.2): на этом телефоне, включены по умолчанию. */
    val shopDots: StateFlow<Boolean> = _shopDots.asStateFlow()

    fun setShopDots(on: Boolean) {
        box.write(SHOP_DOTS, if (on) null else OFF)
        _shopDots.value = on
    }

    private val _noticeShop = MutableStateFlow(box.read(NOTICE_SHOP) != OFF)
    private val _noticeGifts = MutableStateFlow(box.read(NOTICE_GIFTS) != OFF)

    /** Уведомления «Покупки» (шаг 1.9г): что добавили, кто идёт в магазин. На этом телефоне, включены по умолчанию. */
    val noticeShop: StateFlow<Boolean> = _noticeShop.asStateFlow()

    /** Уведомления «Подарки» (шаг 1.9г): новые желания, кто что дарит. На этом телефоне, включены по умолчанию. */
    val noticeGifts: StateFlow<Boolean> = _noticeGifts.asStateFlow()

    fun setNoticeShop(on: Boolean) {
        box.write(NOTICE_SHOP, if (on) null else OFF)
        _noticeShop.value = on
    }

    fun setNoticeGifts(on: Boolean) {
        box.write(NOTICE_GIFTS, if (on) null else OFF)
        _noticeGifts.value = on
    }

    private val _noticeMenu = MutableStateFlow(box.read(NOTICE_MENU) != OFF)

    /** Уведомления «Меню» (шаг 4.1): «Твою хотелку поставили на четверг». На этом телефоне, включены по умолчанию. */
    val noticeMenu: StateFlow<Boolean> = _noticeMenu.asStateFlow()

    fun setNoticeMenu(on: Boolean) {
        box.write(NOTICE_MENU, if (on) null else OFF)
        _noticeMenu.value = on
    }

    private val _menuSnack = MutableStateFlow(box.read(MENU_SNACK) == ON)

    /** Перекус в меню недели (04-menu п. 4.2): на этом телефоне, выключен по умолчанию. */
    val menuSnack: StateFlow<Boolean> = _menuSnack.asStateFlow()

    fun setMenuSnack(on: Boolean) {
        box.write(MENU_SNACK, if (on) ON else null)
        _menuSnack.value = on
    }

    private val _pushToken = MutableStateFlow<String?>(null)

    /** Токен тихих пушей этого телефона (шаг 1.9в): Android — Firebase, iPhone — APNs; серверу его несёт [registerPush]. */
    val pushToken: StateFlow<String?> = _pushToken.asStateFlow()

    /** Телефон выдал токен пушей (при запуске или сменил его сам). Пустой — не в счёт. */
    fun pushToken(token: String?) {
        token?.trim()?.takeIf { it.isNotEmpty() }?.let { _pushToken.value = it }
    }

    /**
     * Сообщить серверу токен пушей, если этому входу он ещё не известен (`Syncer`, пока приложение открыто).
     * Новый вход — новый телефон на сервере: отметка «сообщили» стирается при входе и выходе. Не вышло — `false`.
     */
    internal suspend fun registerPush(): Boolean {
        val push = _pushToken.value ?: return true
        if (box.read(PUSH_SENT) == push) return true
        val done = authorized { api, token -> api.pushToken(token, push) }
        if (done is Outcome.Ok) box.write(PUSH_SENT, push)
        return done is Outcome.Ok
    }

    /** Подарки (этап 2): желания, позже — тайное. */
    val gifts: GiftsRepo = GiftsRepo(this)
    val shop: ShopRepo = ShopRepo(this)
    val menu: MenuRepo = MenuRepo(this)

    /** Фото (шаг 2.2а): отправить, получить. */
    val photos: PhotosRepo = PhotosRepo(this)

    /** «Получить код»: письмо на [email]. Неверный адрес до сервера не уходит. */
    suspend fun requestCode(email: String): Outcome<CodeRequested> {
        val clean = Emails.normalize(email) ?: return Outcome.Failed(FORM, LoginTexts.EMAIL_WRONG)
        return call { api.requestCode(clean).let { CodeRequested(clean, it.resendSeconds, it.validMinutes) } }
    }

    /**
     * Шестая цифра введена: проверить [code]. Вошли — прежние данные телефона стираются (на нём мог быть
     * другой человек, а у него свои тайны подарков), открывается чистая база, состояние — [SessionState.SignedIn].
     */
    suspend fun verify(email: String, code: String): Outcome<Account> {
        val clean = Emails.normalize(email) ?: return Outcome.Failed(FORM, LoginTexts.EMAIL_WRONG)
        val digits = LoginCodes.clean(code)
        if (!LoginCodes.isComplete(digits)) return Outcome.Failed(FORM, "Введите все ${LoginCodes.LENGTH} цифр")
        return call { signedInWith(api.verify(clean, digits, deviceName)) }
    }

    /**
     * «Войти по QR-коду» (01-family п. 1.1): код, который взрослый показал в «Семья → Тёма → Войти на его
     * телефоне». Вошли — как после почты: прежние данные телефона стираются.
     */
    suspend fun qrLogin(code: String): Outcome<Account> = call { signedInWith(api.qrLogin(code, deviceName)) }

    /** Приглашение ребёнка без почты: имя ([name]) и сразу в семье. */
    suspend fun inviteLogin(code: String, name: String): Outcome<Account> {
        val clean = FamilyRules.cleanName(name) ?: return Outcome.Failed(FORM, FamilyRepo.NAME_WRONG)
        return call { signedInWith(api.inviteLogin(code, deviceName, clean)) }
    }

    private suspend fun signedInWith(login: LoginResponse): Account {
        data.wipe()
        family.clear()
        box.write(PUSH_SENT, null)
        box.write(TOKEN, login.token)
        remember(login.account)
        data.store()
        _state.value = SessionState.SignedIn(login.account)
        return login.account
    }

    /**
     * При запуске и возврате в приложение: действует ли вход, свежий профиль. Без токена — ко входу (с экрана
     * «Обновите» тоже: следующий запрос снова спросит сервер).
     */
    suspend fun refresh(): Outcome<Unit> {
        val token = box.read(TOKEN)
        if (token == null) {
            _state.value = SessionState.SignedOut
            return Outcome.Ok(Unit)
        }
        return call { accountChanged(api.me(token)) }
    }

    /** «Мои телефоны»: этот — первым. */
    suspend fun devices(): Outcome<List<DeviceInfo>> = signedIn { token -> api.devices(token).devices }

    suspend fun garage() = signedIn { api.garage(it) }
    suspend fun saveCar(write: GarageWrite) = signedIn { api.saveCar(it, write) }
    suspend fun garagePhoto(id: String, entry: String) = signedIn { api.garageFile(it, id, "photo/$entry") }
    suspend fun garagePdf(id: String, costs: Boolean, notes: Boolean) =
        signedIn { api.garageFile(it, id, "pdf?costs=$costs&notes=$notes") }

    /**
     * «Выйти на этом телефоне» в «Мои телефоны»: свой — обычный [logout], другой — сервер забывает его токен, и
     * тот телефон сотрёт свои данные, как только выйдет на связь. Уже вышел — тоже удача.
     */
    suspend fun signOutDevice(device: DeviceInfo): Outcome<Unit> {
        if (device.current) return logout()
        val done = signedIn { token -> api.signOutDevice(token, device.id) }
        return if (done is Outcome.Failed && done.code == ErrorCodes.DEVICE_NOT_FOUND) Outcome.Ok(Unit) else done.map { }
    }

    /**
     * «Выйти»: сервер забывает токен, если ответит; телефон стирает базу и токен в любом случае — без связи
     * токен на сервере остаётся, его выводят из «Мои телефоны» другого телефона.
     */
    suspend fun logout(): Outcome<Unit> {
        val token = box.read(TOKEN)
        if (token != null) {
            try {
                api.logout(token)
            } catch (e: ApiError) {
                // Без связи или токен уже не действует — выходим всё равно.
            }
        }
        signOut()
        return Outcome.Ok(Unit)
    }

    /** Запрос вошедшего — для семьи и обмена: токен, 401 — выход со стиранием, 426 — «Обновите». */
    internal suspend fun <T> authorized(block: suspend (SemsovetApi, String) -> T): Outcome<T> = signedIn { token -> block(api, token) }

    /** Запрос без входа: что за приглашение. */
    internal suspend fun <T> open(block: suspend (SemsovetApi) -> T): Outcome<T> = call { block(api) }

    /**
     * Сервер прислал свежего человека. Сменился `personId` (вышел из семьи, его удалили, принял профиль) —
     * данные прежней семьи на телефоне стираются: новая семья не должна видеть старых тайн и наоборот.
     */
    internal suspend fun accountChanged(account: Account) {
        val before = (_state.value as? SessionState.SignedIn)?.account
        if (before != null && before.personId != account.personId) data.wipe()
        remember(account)
        _state.value = SessionState.SignedIn(account)
    }

    /** Кто вошёл, если вошёл. */
    internal fun account(): Account? = (_state.value as? SessionState.SignedIn)?.account

    /** Записи семьи на телефоне — для обмена (шаг 1.9а). */
    internal suspend fun store(): LocalStore = data.store()

    /** Стереть данные семьи на телефоне, оставив вход: семью удалили или человек перешёл в другую. */
    internal suspend fun wipeData() = data.wipe()

    private suspend fun <T> signedIn(block: suspend (String) -> T): Outcome<T> {
        val token = box.read(TOKEN) ?: run {
            signOut()
            return Outcome.Failed(ErrorCodes.UNAUTHORIZED, "Войдите заново")
        }
        return call { block(token) }
    }

    /** Запрос к серверу: ошибки — в [Outcome.Failed], 401 — выход со стиранием, 426 — «Обновите Семсовет». */
    private suspend fun <T> call(block: suspend () -> T): Outcome<T> = try {
        Outcome.Ok(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: ApiError) {
        when (e.code) {
            ErrorCodes.UNAUTHORIZED -> signOut()
            ErrorCodes.UPDATE_REQUIRED -> _state.value = SessionState.UpdateRequired(e.message)
        }
        Outcome.Failed(e.code, e.message, e.retryAfter)
    }

    /** Стереть всё этого входа: базу семьи, токен, профиль — и показать вход. */
    private suspend fun signOut() {
        data.wipe()
        box.write(TOKEN, null)
        box.write(ACCOUNT, null)
        box.write(PUSH_SENT, null)
        family.clear()
        _state.value = SessionState.SignedOut
    }

    private fun remember(account: Account) = box.write(ACCOUNT, WireJson.encodeToString(Account.serializer(), account))

    /** При запуске: есть токен — вошли (профиль из хранилища, без сети); нет — вход. */
    private fun initial(): SessionState {
        if (box.read(TOKEN) == null) return SessionState.SignedOut
        val account = box.read(ACCOUNT)?.let { runCatching { WireJson.decodeFromString(Account.serializer(), it) }.getOrNull() }
        return if (account != null) SessionState.SignedIn(account) else SessionState.SignedOut
    }

    companion object {
        /** Ключи в [SecretBox]. */
        const val TOKEN = "token"
        private const val REMINDERS = "reminders"
        private const val SCREEN_ON = "screen_on"
        private const val SHOP_DOTS = "shop_dots"
        private const val PUSH_SENT = "push_sent"
        private const val NOTICE_SHOP = "notice_shop"
        private const val NOTICE_GIFTS = "notice_gifts"
        private const val NOTICE_MENU = "notice_menu"
        private const val MENU_SNACK = "menu_snack"
        private const val ON = "on"
        private const val OFF = "off"
        const val ACCOUNT = "account"
        const val FAMILY = "family"

        /** Код ошибки формы — до сервера запрос не дошёл. */
        const val FORM = "form"
    }
}

/** Ok с другим значением; ошибка — та же. */
inline fun <T, R> Outcome<T>.map(transform: (T) -> R): Outcome<R> = when (this) {
    is Outcome.Ok -> Outcome.Ok(transform(value))
    is Outcome.Failed -> this
}
