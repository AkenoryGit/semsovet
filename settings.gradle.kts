rootProject.name = "semsovet"

pluginManagement {
    repositories {
        // На машинах GitHub (CI) Maven Central отказывает общим адресам (429) — там первым идёт его официальное
        // зеркало от Google. В облачной сессии и на компьютере — обычный Maven Central.
        if (System.getenv("CI") != null) {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        // На машинах GitHub (CI) Maven Central отказывает общим адресам (429) — там первым идёт его официальное
        // зеркало от Google. В облачной сессии и на компьютере — обычный Maven Central.
        if (System.getenv("CI") != null) {
            maven("https://maven-central.storage-download.googleapis.com/maven2/")
        }
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

// Модули — docs/architecture.md, п. 2. iosApp появится на шаге 1.2, server и deploy — на 1.5.
include(":shared:core")
include(":shared:data")
include(":shared:ui")
include(":androidApp")
include(":server")
