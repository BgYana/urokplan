plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(libs.coroutines.swing)
    implementation(libs.lifecycle.viewmodel)
}

compose.desktop {
    application {
        mainClass = "urokplan.client.desktop.MainKt"
        nativeDistributions {
            packageName = "UrokPlan"
            packageVersion = "1.0.0"
            modules("java.net.http", "java.prefs", "jdk.unsupported")
        }
    }
}
