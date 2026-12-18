import java.security.MessageDigest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

val lightPreview = providers.gradleProperty("lightPreview").orNull == "true"
val phonePreview = providers.gradleProperty("phonePreview").orNull == "true"
require(!lightPreview || phonePreview) { "Light preview must use the isolated phonePreview application ID." }
androidComponents.beforeVariants(androidComponents.selector().withBuildType("release")) {
    if (lightPreview) it.enable = false
}

android {
    namespace = "com.dreamquick.app"
    compileSdk = libs.versions.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.dreamquick.app"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = if (lightPreview) 5 else 6
        versionName = "0.2.2"
        buildConfigField("boolean", "ENGINES_INCLUDED", (!lightPreview).toString())

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    if (lightPreview) {
        // No downloadable native code. The normal signed APK upgrades this build in place.
        packaging.jniLibs.excludes += setOf(
            "lib/*/libsherpa-onnx-jni.so", "lib/*/libonnxruntime.so", "lib/*/libonnxruntime4j_jni.so"
        )
    } else {
        assetPacks += setOf(":dream_speech", ":dream_semantics")
    }
    // AGP merges transitive JNI inputs before applying the variant's output ABI filter.
    packaging.jniLibs.excludes += "lib/x86/*.so"
    // Local model files are optional pack inputs. The base APK must not duplicate them.
    sourceSets.getByName("main").assets.setSrcDirs(listOf("src/base/assets"))
    if (phonePreview) {
        sourceSets.getByName("debug").res.srcDir(if (lightPreview) "src/lightPreview/res" else "src/phonePreview/res")
    }

    buildTypes {
        debug {
            // Only x86 ships a conflicting dynamic ORT inside the pinned Sherpa archive.
            // Never use pickFirst for libraries built against different native ABIs.
            if (phonePreview) {
                applicationIdSuffix = ".preview"
                ndk { abiFilters += "arm64-v8a" }
            } else {
                ndk { abiFilters += setOf("arm64-v8a", "armeabi-v7a", "x86_64") }
            }
        }
        release {
            // First store release targets arm64 phones; other ABIs remain available in Debug.
            ndk { abiFilters += "arm64-v8a" }
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    androidResources {
        noCompress += listOf("onnx")
    }

    composeOptions {
        kotlinCompilerExtensionVersion = libs.versions.composeCompiler.get()
    }
}

// A clean checkout is enough for APKs. Store bundles must never ship empty Play packs.
val verifyModelInputs by tasks.registering {
    val speech = "app/src/main/assets/sherpa-onnx/sherpa-onnx-paraformer-zh-2023-09-14"
    val semantics = "dream_semantics/src/main/assets"
    val assets = mapOf(
        "$speech/model.int8.onnx" to "f36a0433bcf096bd6d6f11b80a3ac8bed110bdca632fe0d731df8d1a84475945",
        "$speech/tokens.txt" to "59aba8873a2ed1e122c25fee421e25f283b63290efbde85c1f01a853d83cb6e6",
        "$semantics/model_qint8_arm64.onnx" to "783fea82d71a58179b830a4dbd2d58447e640609e98eedf9ffa12622d375a672",
        "$semantics/tokenizer.json" to "2c3387be76557bd40970cec13153b3bbf80407865484b209e655e5e4729076b8",
    ).mapKeys { rootProject.file(it.key) }
    doLast {
        assets.forEach { (file, expected) ->
            check(file.isFile) { "Missing ${file.name}. Run python tools/fetch_models.py all before bundling." }
            val sha = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(128 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count == -1) break
                    sha.update(buffer, 0, count)
                }
            }
            check(sha.digest().joinToString("") { "%02x".format(it) } == expected) {
                "Model checksum mismatch for ${file.name}"
            }
        }
    }
}
tasks.matching { it.name.startsWith("assetPack") && it.name.endsWith("PreBundleTask") }.configureEach {
    dependsOn(verifyModelInputs)
}

dependencies {
    implementation(project(":core:embedding"))
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.biometric)
    implementation(libs.play.ai.delivery)
    implementation(libs.androidx.work.runtime)
    testImplementation(libs.junit4)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.compose.test.junit)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    implementation(project(":core:audio"))
    implementation(project(":core:common"))
    implementation(project(":core:database"))
    implementation(project(":core:datastore"))
    implementation(project(":core:domain"))
    implementation(project(":core:model"))
    implementation(project(":core:ui"))
    implementation(project(":feature:home"))
    implementation(project(":feature:record"))
    implementation(project(":feature:history"))
    implementation(project(":feature:detail"))
    implementation(project(":feature:review"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:wake"))

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
