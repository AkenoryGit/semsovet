package com.akenory.semsovet.android

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.akenory.semsovet.core.wire.Platform
import com.akenory.semsovet.ui.SemsovetApp
import com.akenory.semsovet.ui.components.IncomingLinks
import com.akenory.semsovet.ui.components.PhoneActions
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        // Экран во весь размер: строка состояния и полоса жестов — поверх, значки — по теме телефона.
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val session = (application as SemsovetApplication).session
        val phone = AndroidPhone(this)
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
        intent?.takeIf { it.action == Intent.ACTION_VIEW }?.dataString?.let(IncomingLinks.shared::open)
    }
}

/**
 * «Поделиться» — выбор приложения Android, «Скопировать» — буфер обмена (Android сам покажет, что скопировано),
 * камера — сканер Google Play services: своё окно камеры, разрешение приложению не нужно.
 */
private class AndroidPhone(private val activity: ComponentActivity) : PhoneActions {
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
}
