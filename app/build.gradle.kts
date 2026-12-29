plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val debugStoreFile = System.getenv("BASTET_KEYSTORE_PATH")
val debugStorePassword = System.getenv("BASTET_KEYSTORE_PASSWORD")
val debugKeyAlias = System.getenv("BASTET_KEY_ALIAS")
val debugKeyPassword = System.getenv("BASTET_KEY_PASSWORD")
val hasPersistentDebugSigning = listOf(
    debugStoreFile, debugStorePassword, debugKeyAlias, debugKeyPassword
).all { !it.isNullOrBlank() }

val releaseStoreFile = System.getenv("BASTET_RELEASE_KEYSTORE_PATH")
val releaseStorePassword = System.getenv("BASTET_RELEASE_STORE_PASSWORD")
val releaseKeyAlias = System.getenv("BASTET_RELEASE_KEY_ALIAS")
val releaseKeyPassword = System.getenv("BASTET_RELEASE_KEY_PASSWORD")
val hasReleaseSigning = listOf(
    releaseStoreFile, releaseStorePassword, releaseKeyAlias, releaseKeyPassword
).all { !it.isNullOrBlank() }

android {
    namespace = "io.github.yahyasleem404.bastet"
    compileSdk = 35

    defaultConfig {
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        applicationId = "io.github.yahyasleem404.bastet"
        minSdk = 30
        targetSdk = 35
        versionCode = 2
        versionName = "0.2"
    }

    signingConfigs {
        if (hasPersistentDebugSigning) {
            create("persistentDebug") {
                storeFile = file(requireNotNull(debugStoreFile))
                storePassword = requireNotNull(debugStorePassword)
                keyAlias = requireNotNull(debugKeyAlias)
                keyPassword = requireNotNull(debugKeyPassword)
            }
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(requireNotNull(releaseStoreFile))
                storePassword = requireNotNull(releaseStorePassword)
                keyAlias = requireNotNull(releaseKeyAlias)
                keyPassword = requireNotNull(releaseKeyPassword)
            }
        }
    }

    buildTypes {
        getByName("debug") {
            if (hasPersistentDebugSigning) {
                signingConfig = signingConfigs.getByName("persistentDebug")
            }
        }
        getByName("release") {
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Debug builds use the persistent developer key in CI when configured;
    // local builds without CI secrets retain Android's standard debug signing.
    // Production release signing remains separate and unchanged.
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    val compose = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.palette:palette:1.0.0")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-session:1.5.1")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("io.coil-kt:coil-compose:2.7.0")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:core:1.6.1")
}
