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
    }
}

rootProject.name = "DreamQuick"

include(
    ":app",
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
)
