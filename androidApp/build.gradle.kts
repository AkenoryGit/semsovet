// Приложение для Android: Android 10 и новее, основной телефон — Galaxy Z Fold 8 (CLAUDE.md).
plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

// Номер сборки GitHub Actions: каждая новая сборка ставится поверх предыдущей.
val buildNumber = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull() ?: 1

// Свой ключ подписи (docs/architecture.md, п. 8): сборка в Actions кладёт его из секретов GitHub в файл
// и передаёт путь и пароли переменными. Секретов нет (сборка на компьютере, пока ключ не заведён) —
// подпись открытым отладочным ключом из репозитория, как в Персоналке.
val ownKey: String? = providers.environmentVariable("SIGNING_KEYSTORE_PATH").orNull?.takeIf { it.isNotBlank() }

// Тихие пуши (шаг 1.9в), как в Планово: настройки Firebase — из google-services.json (его выдаёт консоль Firebase;
// секретов в нём нет — те же значения лежат в любом APK). Плагин Google Services не нужен: четыре значения идут
// в BuildConfig, Firebase запускается из кода — только у вошедшего. Файла нет — пушей нет, остальное работает.
val firebase: Map<String, String> = file("google-services.json").takeIf { it.exists() }?.readText()?.let { json ->
    fun field(name: String) = Regex("\"$name\"\\s*:\\s*\"([^\"]*)\"").find(json)?.groupValues?.get(1).orEmpty()
    mapOf(
        "APP_ID" to field("mobilesdk_app_id"),
        "API_KEY" to field("current_key"),
        "PROJECT_ID" to field("project_id"),
        "SENDER_ID" to field("project_number"),
    )
}.orEmpty()

android {
    namespace = "com.akenory.semsovet"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        // Имя пакета не меняется никогда (docs/architecture.md, п. 1).
        applicationId = "com.akenory.semsovet"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = buildNumber
        versionName = "0.1.$buildNumber"
        for (key in listOf("APP_ID", "API_KEY", "PROJECT_ID", "SENDER_ID")) {
            buildConfigField("String", "FIREBASE_$key", "\"${firebase[key].orEmpty()}\"")
        }
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        // Один ключ для всех сборок: APK из любой сборки ставится поверх прежнего без удаления.
        // Смена ключа (отладочный → свой) требует один раз удалить приложение и поставить заново.
        getByName("debug") {
            if (ownKey != null) {
                storeFile = file(ownKey)
                storePassword = providers.environmentVariable("SIGNING_STORE_PASSWORD").get()
                keyAlias = providers.environmentVariable("SIGNING_KEY_ALIAS").get()
                keyPassword = providers.environmentVariable("SIGNING_KEY_PASSWORD").get()
            } else {
                storeFile = file("debug.keystore")
                storePassword = "android"
                keyAlias = "androiddebugkey"
                keyPassword = "android"
            }
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":shared:ui"))
    implementation(libs.androidx.activity.compose)
    // «Войти по QR-коду» (шаг 1.8б): сканер Google Play services — без своей камеры и разрешения на неё.
    implementation(libs.play.services.code.scanner)
    // Окна выбора фото и камеры (шаг 2.2а) — registerForActivityResult: сканер тянет старый Fragment, нужен от 1.3.
    implementation(libs.androidx.fragment)
    // Виджет «Продукты» (шаг 3.4): Glance рисует виджет из Compose-подобного кода.
    implementation(libs.androidx.glance.appwidget)
    // Тихие пуши от сервера семьи (шаг 1.9в): Firebase Cloud Messaging, без аналитики.
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)
}
