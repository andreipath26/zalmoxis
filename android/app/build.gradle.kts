import java.security.MessageDigest
import groovy.json.JsonOutput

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
        ndk { abiFilters += "arm64-v8a" }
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
    // Gallery 1.0.24 task runtimes: multimodal embeddings, interactive segmentation and decisions.
    implementation("com.google.mediapipe:tasks-retrieval:1.2.0")
    implementation("com.google.mediapipe:tasks-vision:1.2.0")
    implementation("com.google.mediapipe:tasks-decision:1.2.3")
    // Gallery's separate system-backed AICore, camera, video and XR demos.
    implementation("com.google.mlkit:genai-prompt:1.0.0-beta5")
    implementation("com.google.mlkit:genai-decision:1.0.0-alpha1")
    implementation("androidx.camera:camera-core:1.4.2")
    implementation("androidx.camera:camera-camera2:1.4.2")
    implementation("androidx.camera:camera-lifecycle:1.4.2")
    implementation("androidx.camera:camera-view:1.4.2")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-transformer:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("androidx.xr.projected:projected:1.0.0-alpha14")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation(platform("androidx.compose:compose-bom:2026.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.work:work-runtime-ktx:2.12.0")
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.20.1")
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

tasks.register("exportRuntimeLicenseInventory") {
    val output = layout.buildDirectory.file("reports/licensing/runtime-artifacts.json")
    outputs.file(output)
    outputs.upToDateWhen { false }
    doLast {
        val records = listOf("debugRuntimeClasspath", "releaseRuntimeClasspath").flatMap { name ->
            configurations.getByName(name).resolvedConfiguration.resolvedArtifacts.map { artifact ->
                val digest = MessageDigest.getInstance("SHA-256")
                artifact.file.inputStream().use { stream ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        digest.update(buffer, 0, count)
                    }
                }
                mapOf("configuration" to name, "component" to artifact.moduleVersion.id.toString(),
                    "filename" to artifact.file.name,
                    "sha256" to digest.digest().joinToString("") { "%02x".format(it.toInt() and 255) })
            }
        }.sortedBy { it["configuration"] + ":" + it["component"] + ":" + it["filename"] }
        val destination = output.get().asFile
        destination.parentFile.mkdirs()
        destination.writeText(JsonOutput.prettyPrint(JsonOutput.toJson(records)))
    }
}

val bundleLegalNotices by tasks.registering(Sync::class) {
    from(rootProject.projectDir.parentFile) {
        include("LICENSE", "THIRD_PARTY_NOTICES.md", "LICENSES/Apache-2.0.txt",
            "LICENSES/ZALMOXIS-PROPRIETARY.txt", "LICENSES/third-party/**", "android/VOICE_MODEL_ATTRIBUTION.md")
    }
    into(layout.buildDirectory.dir("generated/legalAssets/legal"))
}
android.sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/legalAssets").get().asFile)
tasks.named("preBuild").configure { dependsOn(bundleLegalNotices) }
