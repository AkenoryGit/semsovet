import java.util.zip.ZipFile

// Сервер (docs/architecture.md, п. 6): Ktor 3, Java 21, PostgreSQL 16 + Flyway. Шаг 1.5 — каркас: настройки
// из окружения, миграции при запуске, /health, журнал правок; шаг 1.7 — вход по коду из письма, токены телефонов.
// Правила и JSON обмена — те же, что в телефоне (shared/core).
plugins {
    alias(libs.plugins.kotlin.jvm)
    application
}

kotlin {
    jvmToolchain(21)
}

application {
    mainClass.set("com.akenory.semsovet.server.MainKt")
}

// Номер версии — номер сборки Actions, как у APK (0.1.N): /health показывает, какая версия сейчас на сервере.
val buildNumber = providers.environmentVariable("GITHUB_RUN_NUMBER").orNull?.toIntOrNull() ?: 1
version = "0.1.$buildNumber"

dependencies {
    implementation("org.apache.pdfbox:pdfbox:3.0.8")
    implementation(project(":shared:core"))
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.netty)
    implementation(libs.ktor.server.call.logging)
    implementation(libs.ktor.server.auto.head.response)
    implementation(libs.ktor.server.content.negotiation)
    implementation(libs.ktor.server.status.pages)
    implementation(libs.ktor.server.body.limit)
    implementation(libs.ktor.server.websockets)
    implementation(libs.ktor.serialization.kotlinx.json)
    implementation(libs.postgresql)
    implementation(libs.hikari)
    implementation(libs.flyway.core)
    implementation(libs.flyway.postgresql)
    implementation(libs.logback.classic)
    testImplementation(libs.kotlin.test)
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.client.content.negotiation)
    // Сквозной тест «телефоны через сервер» (шаг 1.9а): база телефона, PhoneSync и Syncer — настоящие, на JVM.
    testImplementation(project(":shared:data"))
}

// Списки служб (META-INF/services) в библиотеках совпадают по имени: у Flyway поддержка PostgreSQL — отдельной
// библиотекой со своим списком. В один файл они складываются строками, иначе остался бы только первый.
val mergedServices = tasks.register("mergedServices") {
    val jars = configurations.runtimeClasspath
    val out = layout.buildDirectory.dir("merged-services")
    inputs.files(jars)
    outputs.dir(out)
    doLast {
        val lines = sortedMapOf<String, LinkedHashSet<String>>()
        for (jar in jars.get().filter { it.name.endsWith(".jar") }) {
            ZipFile(jar).use { zip ->
                for (entry in zip.entries().toList()) {
                    if (entry.isDirectory || !entry.name.startsWith("META-INF/services/")) continue
                    val text = zip.getInputStream(entry).bufferedReader().readText()
                    lines.getOrPut(entry.name) { LinkedHashSet() } += text.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
                }
            }
        }
        val root = out.get().asFile
        root.deleteRecursively()
        lines.forEach { (name, services) -> root.resolve(name).apply { parentFile.mkdirs() }.writeText(services.joinToString("\n", postfix = "\n")) }
    }
}

// Один файл для VPS: `java -jar semsovet-server.jar`. Выкладку на сервер добавит шаг 1.6.
tasks.register<Jar>("serverJar") {
    archiveFileName.set("semsovet-server.jar")
    manifest {
        attributes(
            "Main-Class" to application.mainClass.get(),
            "Implementation-Version" to project.version,
        )
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(sourceSets.main.get().output)
    from(mergedServices)
    dependsOn(configurations.runtimeClasspath)
    from({ configurations.runtimeClasspath.get().filter { it.name.endsWith(".jar") }.map { zipTree(it) } }) {
        exclude("META-INF/services/**")
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/versions/9/module-info.class", "module-info.class")
    }
}

// Тесты базы идут на настоящем PostgreSQL 16: в Actions — служба сборки, в облачной сессии и у себя —
// адрес в SEMSOVET_TEST_DB_URL (CLAUDE.md → «Сборка»).
tasks.test {
    useJUnit()
    environment("LC_ALL", "C.UTF-8")
}

// Кириллица в сервисной книжке, тот же шрифт, что в приложении.
tasks.processResources {
    from(rootProject.file("shared/ui/src/commonMain/composeResources/font/inter_regular.ttf"))
}
