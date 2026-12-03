pluginManagement {
    includeBuild("build-logic")
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

rootProject.name = "urokplan"

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral()
    }
}

include(":server:integration-tests")
include(":platform:database")
include(":platform:contracts")
include(":platform:transport")
include(":identity")
include(":relationships")
include(":courses")
include(":scheduling")
include(":billing")
include(":learning")
