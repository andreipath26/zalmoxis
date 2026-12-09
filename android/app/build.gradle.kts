plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
val updateKeystorePath = System.getenv("ZALMOXIS_KEYSTORE_PATH")
val updateStorePassword = System.getenv("ZALMOXIS_KEYSTORE_PASSWORD")
val updateKeyAlias = System.getenv("ZALMOXIS_KEY_ALIAS")
val updateKeyPassword = System.getenv("ZALMOXIS_KEY_PASSWORD")
val canSignUpdates = listOf(
    updateKeystorePath, updateStorePassword, updateKeyAlias, updateKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "com.zalmoxis.app"
    ndkVersion = "28.2.13676358"
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
    defaultConfig {
        applicationId = "com.zalmoxis.app"
        minSdk = 26
        // CI may select the emulator ABI for connected instrumentation tests.
        // Normal builds and release artifacts remain ARM64 by default.
        val instrumentationAbi = providers.gradleProperty("zalmoxis.instrumentationAbi").orNull
        ndk { abiFilters += (instrumentationAbi ?: "arm64-v8a") }
        targetSdk = 36
        versionCode = System.getenv("GITHUB_RUN_NUMBER")?.toIntOrNull()?.let { 100_000 + it } ?: 1
        versionName = "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    if (canSignUpdates) {
        signingConfigs {
            create("updates") {
                storeFile = file(requireNotNull(updateKeystorePath))
                storePassword = updateStorePassword
                keyAlias = updateKeyAlias
                keyPassword = updateKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (canSignUpdates) signingConfig = signingConfigs.getByName("updates")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.mlkit:text-recognition:16.0.1")
    implementation("com.google.mediapipe:tasks-text:0.10.32")
    implementation("org.jsoup:jsoup:1.21.1")
    implementation("com.google.mediapipe:tasks-audio:1.2.2")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.18.1")
    implementation("com.google.mlkit:genai-speech-recognition:1.0.0-alpha2")
    implementation("com.google.mlkit:genai-text-to-speech:1.0.0-alpha1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("io.modelcontextprotocol:kotlin-sdk-server:0.16.0")
    implementation("io.ktor:ktor-server-cio:3.5.2")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
}
