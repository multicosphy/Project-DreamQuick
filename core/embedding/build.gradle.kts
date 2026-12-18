import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
}

android {
    namespace = "com.dreamquick.core.embedding"
    compileSdk = libs.versions.compileSdk.get().toInt()
    defaultConfig { minSdk = libs.versions.minSdk.get().toInt() }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// Check both PT_LOAD and the RELRO end in the final APK before changing this build.
val ort = "com.microsoft.onnxruntime:onnxruntime-android:1.24.3"
val ortArchive = configurations.detachedConfiguration(dependencies.create("$ort@aar"))
val verifyOrtArchive by tasks.registering {
    inputs.files(ortArchive)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256")
        ortArchive.singleFile.inputStream().buffered().use { input ->
            val bytes = ByteArray(64 * 1024)
            while (true) {
                val size = input.read(bytes)
                if (size < 0) break
                digest.update(bytes, 0, size)
            }
        }
        val actual = digest.digest().joinToString("") { "%02x".format(it) }
        check(actual == "67397e4a970e75617f765d2015ceaf911917e1d822276cfb5792744e8085cbce") {
            "Unexpected ONNX Runtime AAR checksum: $actual"
        }
    }
}

tasks.named("preBuild") { dependsOn(verifyOrtArchive) }

dependencies {
    implementation(ort)
    implementation("com.google.code.gson:gson:2.11.0")
    testImplementation(libs.junit4)
}
