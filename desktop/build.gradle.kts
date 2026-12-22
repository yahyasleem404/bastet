plugins {
    kotlin("jvm") version "2.0.21"
    kotlin("plugin.compose") version "2.0.21"
    id("org.jetbrains.compose") version "1.7.3"
}

group = "io.github.yahyasleem404"
version = "0.1.0"

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation("net.jthink:jaudiotagger:3.0.1")
    implementation("org.json:json:20240303")
}

compose.desktop {
    application {
        mainClass = "io.github.yahyasleem404.bastet.desktop.MainKt"
        nativeDistributions {
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Rpm)
            packageName = "bastet"
            packageVersion = "0.1.0"
            description = "Offline-first music collector's player"
            vendor = "Bastet"
            linux {
                packageName = "bastet"
                debMaintainer = "Bastet"
                menuGroup = "AudioVideo"
                appRelease = "1"
            }
        }
    }
}
