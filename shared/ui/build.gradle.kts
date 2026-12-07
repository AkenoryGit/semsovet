import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Экраны Compose, тема «Семсовет» и компоненты (docs/architecture.md, п. 2).
// JVM-цель — только для тестов экранов на компьютере: runComposeUiTest без телефона и эмулятора.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

// Отрисовка Compose на компьютере (Skia) — своя для системы и процессора, на которых идут тесты.
val composeDesktopNatives: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arm = System.getProperty("os.arch").lowercase().let { it == "aarch64" || it == "arm64" }
    val target = when {
        os.contains("mac") -> if (arm) "macos-arm64" else "macos-x64"
        os.contains("win") -> "windows-x64"
        else -> if (arm) "linux-arm64" else "linux-x64"
    }
    "org.jetbrains.compose.desktop:desktop-jvm-$target:${libs.versions.compose.multiplatform.get()}"
}

kotlin {
    jvmToolchain(21)

    jvm()

    android {
        namespace = "com.akenory.semsovet.ui"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        // Общие тесты идут и как тесты Android на компьютере, без телефона.
        withHostTest {}
        // Шрифты лежат в Compose Resources: на Android они едут в APK как ресурсы библиотеки.
        androidResources {
            enable = true
        }
    }

    // iPhone (шаг 1.2): всё приложение — эти экраны во фреймворке SemsovetUI, его собирает Xcode (iosApp).
    listOf(iosArm64(), iosSimulatorArm64()).forEach { target ->
        target.binaries.framework {
            baseName = "SemsovetUI"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:core"))
            // Вход и данные телефона (шаг 1.7а): экраны получают Session из слоя данных.
            api(project(":shared:data"))
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.ui)
            api(libs.compose.material3)
            implementation(libs.compose.components.resources)
            // QR-код приглашения и входа без почты (шаг 1.8б).
            implementation(libs.qrose)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
        // Тесты экранов — на JVM: Compose там рисуется без Android. Сервер входа в памяти — тот же, что
        // в тестах слоя данных (shared/data/src/fakeServer).
        jvmTest {
            kotlin.srcDir("../data/src/fakeServer/kotlin")
            dependencies {
                implementation(libs.compose.ui.test)
                implementation(composeDesktopNatives)
                implementation(libs.kotlinx.coroutines.swing)
                implementation(libs.ktor.client.mock)
            }
        }
    }
}

// Класс Res шрифтов — в пакете приложения, а не в «semsovet.shared.ui.generated.resources».
compose.resources {
    packageOfResClass = "com.akenory.semsovet.ui.resources"
}
