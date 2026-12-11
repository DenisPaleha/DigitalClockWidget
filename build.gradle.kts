import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.0"
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21"
}

repositories {
    mavenCentral()
    maven("https://maven.pkg.jetbrains.space/public/p/compose/dev")
    google()
}

dependencies {
    implementation(compose.desktop.currentOs)
    // Библиотека JNA для вызова Windows API (GetLastInputInfo)
    implementation("net.java.dev.jna:jna:5.14.0")
    implementation("net.java.dev.jna:jna-platform:5.14.0")
}

compose.desktop {
    application {
        mainClass = "MainKt"

        nativeDistributions {
            targetFormats(
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Exe,
                org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi
            )
            packageName = "DigitalClockWidget"
            packageVersion = "1.0.0"

            windows {
                menuGroup = "Digital Clock"
                upgradeUuid = "8f4b3c12-9d7e-4a1b-8c2f-5e6d7a8b9c01"
                iconFile.set(project.file("src/main/resources/icons/app.ico"))
            }
        }
    }
}