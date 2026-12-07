import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Модели и правила «Семсовета» (docs/architecture.md, п. 2): кому что видно, порядок, сроки, форматы.
// Только общий Kotlin — без java.* и Android: модуль собирается и под iPhone.
plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    // Что ходит между телефоном и сервером (core/wire, шаг 1.7) — классы @Serializable, одни на обе стороны.
    alias(libs.plugins.kotlin.serialization)
}

kotlin {
    jvmToolchain(21)

    // JVM — для быстрых тестов правил на компьютере.
    jvm()

    android {
        namespace = "com.akenory.semsovet.core"
        compileSdk = libs.versions.android.compileSdk.get().toInt()
        minSdk = libs.versions.android.minSdk.get().toInt()
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
        // Общие тесты идут и как тесты Android на компьютере, без телефона.
        withHostTest {}
    }

    iosArm64()
    iosSimulatorArm64()

    sourceSets {
        commonMain.dependencies {
            api(libs.kotlinx.serialization.json)
            // Даты по-русски («вт 22.12», «был на связи вчера», шаг 1.7а) — в поясе телефона.
            api(libs.kotlinx.datetime)
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
        }
    }
}
