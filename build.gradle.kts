plugins {
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ktor) apply false // apply false загружает плагины в память Gradle, чтобы подмодули могли подключать их у себя без повторного указания версий.
    id("org.jlleitschuh.gradle.ktlint") version "13.1.0" apply false
}

allprojects {
    group = "ru.urokplan"
    version = "0.1.0-SNAPSHOT"
}

subprojects {
    pluginManager.withPlugin("io.ktor.plugin") {
        tasks.withType<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>().configureEach {
            // gRPC discovers DNS resolvers, channels and load balancers through Java SPI.
            // Keep and merge every provider descriptor when packaging an executable JAR.
            filesMatching("META-INF/services/**") { duplicatesStrategy = DuplicatesStrategy.INCLUDE }
            mergeServiceFiles()
        }
    }
    pluginManager.withPlugin("org.jetbrains.kotlin.jvm") {
        apply(plugin = "org.jlleitschuh.gradle.ktlint")
        extensions.configure<org.jlleitschuh.gradle.ktlint.KtlintExtension> {
            version.set("1.7.1")
            filter { exclude("**/build/**") }
        }
        tasks.named("check") { dependsOn("ktlintCheck") }
    }
}
