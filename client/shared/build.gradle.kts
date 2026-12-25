plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

compose.resources { packageOfResClass = "urokplan.client.resources" }

kotlin {
    compilerOptions { optIn.add("kotlin.time.ExperimentalTime") }
    jvmToolchain(21)
    androidLibrary {
        namespace = "urokplan.client.shared"
        compileSdk = 36
        minSdk = 26
        androidResources.enable = true
    }
    jvm("desktop")
    sourceSets {
        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.components.resources)
            implementation(libs.lifecycle.viewmodel)
            implementation(libs.lifecycle.runtime)
            implementation(libs.navigation)
            implementation(libs.coroutines)
            implementation(libs.datetime)
            implementation(libs.ktor.core)
            implementation(libs.ktor.json)
            implementation(libs.ktor.serialization)
        }
        androidMain.dependencies {
            implementation(libs.ktor.okhttp)
            implementation(libs.activity)
        }
        val desktopMain by getting {
            dependencies {
                implementation(libs.ktor.cio)
                implementation(compose.desktop.currentOs)
                implementation(libs.coroutines.swing)
            }
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.mock)
        }
    }
}
