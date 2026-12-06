import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Слой данных (docs/architecture.md, п. 2): Room 3, репозитории, очередь отправки, файлы на телефоне.
// Пока пустой: база появится на шаге 1.4, обмен через сервер — на 1.9.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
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

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:core"))
        }
    }
}
