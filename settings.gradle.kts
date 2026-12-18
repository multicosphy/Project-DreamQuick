pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "0.8.0"
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        exclusiveContent {
            forRepository {
                ivy {
                    name = "SherpaOfficialRelease"
                    url = uri("https://github.com/k2-fsa/sherpa-onnx/releases/download")
                    patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
                    metadataSources { artifact() }
                }
            }
            filter { includeModule("com.k2fsa.sherpa.onnx", "sherpa-onnx-static-link-onnxruntime") }
        }
    }
}

rootProject.name = "DreamQuick"

include(
    ":app",
    ":dream_speech",
    ":dream_semantics",
    ":core:embedding",
    ":core:common",
    ":core:domain",
    ":core:model",
    ":core:ui",
    ":core:database",
    ":core:datastore",
    ":core:audio",
    ":feature:home",
    ":feature:record",
    ":feature:history",
    ":feature:detail",
    ":feature:review",
    ":feature:settings",
    ":feature:wake",
)
