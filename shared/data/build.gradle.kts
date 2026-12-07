import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Слой данных (docs/architecture.md, п. 2): база телефона на Room 3 (шаг 1.4), вход и токен (1.7а), очередь
// отправки, обмен с сервером (1.9), файлы на телефоне. JVM — для быстрых тестов на компьютере.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.ksp)
    alias(libs.plugins.androidx.room3)
}

kotlin {
    jvmToolchain(21)

    jvm()

    android {
        namespace = "com.akenory.semsovet.data"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    // iPhone: база в папке Application Support приложения (iosMain). Тесты базы под iOS идут на Mac
    // в workflow «iPhone» (шаг 1.2): Linux собирает для iOS только klib.
    iosArm64()
    iosSimulatorArm64()

    compilerOptions {
        // expect object SemsovetDatabaseConstructor — его actual пишет Room.
        freeCompilerArgs.add("-Xexpect-actual-classes")
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:core"))
            api(libs.androidx.room3.runtime)
            api(libs.kotlinx.coroutines.core)
            implementation(libs.androidx.sqlite.bundled)
            // Клиент сервера (шаг 1.7а): JSON — описаниями из core/wire, движок даёт платформа.
            api(libs.ktor.client.core)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        androidMain.dependencies {
            implementation(libs.ktor.client.android)
        }
        iosMain.dependencies {
            implementation(libs.ktor.client.darwin)
        }
        // Сервер входа в памяти (как FakeServer Персоналки) — для тестов слоя данных и экранов (shared/ui).
        jvmTest {
            kotlin.srcDir("src/fakeServer/kotlin")
            dependencies { implementation(libs.ktor.client.mock) }
        }
    }
}

// Room пишет код для каждой цели отдельно.
dependencies {
    add("kspAndroid", libs.androidx.room3.compiler)
    add("kspJvm", libs.androidx.room3.compiler)
    add("kspIosArm64", libs.androidx.room3.compiler)
    add("kspIosSimulatorArm64", libs.androidx.room3.compiler)
}

// Схемы версий базы хранятся в репозитории: по ним Room проверяет и строит переходы, а тест открывает
// базу прежней версии (MigrationTest). Сборка в Actions проверяет, что схема в репозитории свежая.
room3 {
    schemaDirectory("$projectDir/schemas")
}
