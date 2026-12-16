package com.akenory.semsovet.android

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.pm.PackageManager
import com.akenory.semsovet.ui.components.Alarm
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import com.akenory.semsovet.ui.components.IncomingShares
import com.akenory.semsovet.ui.components.SharedItem
import java.nio.ByteBuffer
import androidx.activity.ComponentActivity
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akenory.semsovet.core.gifts.Wishes
import com.akenory.semsovet.core.wire.FileRules
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.data.files.Photo
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.core.layout.Tab
import com.akenory.semsovet.ui.components.IncomingLinks
import com.akenory.semsovet.ui.components.IncomingTabs
import com.akenory.semsovet.ui.components.PhoneActions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private lateinit var phone: AndroidPhone

    companion object {
        const val EXTRA_OPEN = "semsovet.open"
        const val OPEN_SHOP = "shop"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Экран во весь размер: строка состояния и полоса жестов — поверх, значки — по теме телефона.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val session = (application as SemsovetApplication).session
        phone = AndroidPhone(this)
        // Открыли semsovet://i/<код> со страницы приглашения (шаг 1.8б). После пересоздания окна ссылка уже разобрана.
        if (savedInstanceState == null) openLink(intent)
        // Сложение и разложение Fold окно не пересоздают (configChanges в манифесте):
        // Compose перекладывает экран под новую ширину, открытая вкладка остаётся на месте.
        setContent {
            SemsovetApp(
                session = session,
                platform = Platform.ANDROID,
                // Системная «Назад»: общий код не зависит от Android, обработчик даёт платформа (как в Персоналке).
                backHandler = { enabled, onBack -> BackHandler(enabled = enabled, onBack = onBack) },
                phone = phone,
            )
        }
    }

    // Обмен и «есть новое» — пока окно на экране; свёрнуто — будит тихий пуш (шаг 1.9б).
    override fun onStart() {
        super.onStart()
        (application as SemsovetApplication).syncer.start()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) (application as SemsovetApplication).syncer.stop()
    }

    /** Приложение уже открыто (singleTask) — ссылка приходит сюда. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        openLink(intent)
    }

    private fun openLink(intent: Intent?) {
        // Виджет «Продукты» (шаг 3.4): «+» и заголовок открывают «Покупки».
        if (intent?.getStringExtra(EXTRA_OPEN) == OPEN_SHOP) IncomingTabs.shared.open(Tab.SHOP)
        when (intent?.action) {
            Intent.ACTION_VIEW -> intent.dataString?.let(IncomingLinks.shared::open)
            // «Поделиться → Семсовет» (шаг 2.8): ссылка из магазина или скриншот — в шторку «В мой список».
            Intent.ACTION_SEND -> {
                val stream = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (intent.type?.startsWith("image/") == true && stream != null) {
                    phone.photoFrom(stream) { photo -> photo?.let { IncomingShares.shared.open(SharedItem(photos = listOf(it))) } }
                } else {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
                    val subject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.takeIf { it.isNotBlank() && it !in text }
                    listOfNotNull(subject, text).joinToString(" ").takeIf { it.isNotBlank() }?.let { IncomingShares.shared.open(SharedItem(text = it)) }
                }
            }
        }
    }
}

/**
 * «Поделиться» — выбор приложения Android, «Скопировать» — буфер обмена (Android сам покажет, что скопировано),
 * камера — сканер Google Play services: своё окно камеры, разрешение приложению не нужно. Фото (шаг 2.2а) —
 * системный выбор фото (разрешение на галерею не нужно) и приложение камеры; сжатие — здесь, не в главном потоке.
 * Создаётся в `onCreate`: окна выбора регистрируются до показа экрана.
 */
class AndroidPhone(private val activity: ComponentActivity) : PhoneActions {
    override fun sharePdf(bytes: ByteArray): Boolean {
        val dir = File(activity.cacheDir, "service-books").apply { mkdirs() }
        val file = File.createTempFile("semsovet-", ".pdf", dir)
        file.writeBytes(bytes)
        val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.photos", file)
        val send = Intent(Intent.ACTION_SEND).setType("application/pdf")
            .putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        activity.startActivity(Intent.createChooser(send, null))
        return true
    }

    private var picked: ((List<Photo>) -> Unit)? = null
    private var failed: ((String) -> Unit)? = null
    private var max = 1
    private var shot: Uri? = null

    private val gallery = activity.registerForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(Wishes.PHOTOS_MAX)) { uris ->
        compress(uris.take(max))
    }

    private val camera = activity.registerForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        shot?.takeIf { ok }?.let { compress(listOf(it)) }
    }

    // Уведомления на Android 13+ — с разрешения; спрашиваем один раз, когда есть что напомнить (шаг 2.9).
    private val notifications = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun keepScreenOn(on: Boolean) {
        val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        activity.runOnUiThread { if (on) activity.window.addFlags(flag) else activity.window.clearFlags(flag) }
    }

    override fun remind(alarms: List<Alarm>) {
        AndroidReminders.schedule(activity, alarms)
        val prefs = activity.getSharedPreferences("permissions", Context.MODE_PRIVATE)
        if (alarms.isNotEmpty() && Build.VERSION.SDK_INT >= 33 && !prefs.getBoolean(ASKED, false) &&
            activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            prefs.edit().putBoolean(ASKED, true).apply()
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    override fun pickPhotos(camera: Boolean, max: Int, onPicked: (List<Photo>) -> Unit, onFail: (String) -> Unit) {
        picked = onPicked
        failed = onFail
        this.max = max
        try {
            if (camera) {
                // Снимок — во временный файл приложения: камера пишет туда через FileProvider.
                val dir = File(activity.cacheDir, "camera").apply { mkdirs() }
                val file = File(dir, "shot.jpg")
                shot = FileProvider.getUriForFile(activity, "${activity.packageName}.photos", file).also { this.camera.launch(it) }
            } else {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }
        } catch (e: ActivityNotFoundException) {
            onFail(if (camera) "На телефоне нет приложения камеры" else "На телефоне нет галереи")
        }
    }

    private fun compress(uris: List<Uri>) {
        val done = picked ?: return
        val fail = failed
        if (uris.isEmpty()) return
        thread(name = "photos") {
            val photos = runCatching { uris.map { photo(it) } }
            activity.runOnUiThread {
                photos.onSuccess(done).onFailure { fail?.invoke("Не получилось открыть фото — попробуйте другое") }
            }
        }
    }

    override fun photoFrom(bytes: ByteArray, onReady: (Photo?) -> Unit) = decode(onReady) { ImageDecoder.createSource(ByteBuffer.wrap(bytes)) }

    /** Картинка, которой поделились (шаг 2.8). */
    fun photoFrom(uri: Uri, onReady: (Photo?) -> Unit) = decode(onReady) { ImageDecoder.createSource(activity.contentResolver, uri) }

    private fun decode(onReady: (Photo?) -> Unit, source: () -> ImageDecoder.Source) {
        thread(name = "photos") {
            val photo = runCatching { photo(source()) }.getOrNull()
            activity.runOnUiThread { onReady(photo) }
        }
    }

    private fun photo(uri: Uri): Photo = photo(ImageDecoder.createSource(activity.contentResolver, uri))

    /** Большое — до 1600 px (поворот по EXIF ImageDecoder учитывает сам), миниатюра — до 320 px. */
    private fun photo(source: ImageDecoder.Source): Photo {
        val full = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            val (width, height) = FileRules.fit(info.size.width, info.size.height, FileRules.PHOTO_PX)
            decoder.setTargetSize(width, height)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val (width, height) = FileRules.fit(full.width, full.height, FileRules.THUMB_PX)
        val thumb = Bitmap.createScaledBitmap(full, width, height, true)
        return Photo(full.jpeg(), thumb.jpeg())
    }

    private fun Bitmap.jpeg(): ByteArray =
        ByteArrayOutputStream().also { compress(Bitmap.CompressFormat.JPEG, FileRules.JPEG_QUALITY, it) }.toByteArray()

    override fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        activity.startActivity(Intent.createChooser(send, null))
    }

    override fun copy(text: String) {
        val clipboard = activity.getSystemService(ClipboardManager::class.java) ?: return
        clipboard.setPrimaryClip(ClipData.newPlainText("Семсовет", text))
    }

    override fun scanQr(onFound: (String) -> Unit, onFail: (String) -> Unit) {
        val options = GmsBarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
        GmsBarcodeScanning.getClient(activity, options).startScan()
            .addOnSuccessListener { code -> code.rawValue?.let(onFound) }
            .addOnFailureListener {
                onFail("На телефоне нужны сервисы Google Play. Попросите прислать ссылку и вставьте её вместо QR-кода.")
            }
    }

    private companion object {
        const val ASKED = "notifications_asked"
    }
}
