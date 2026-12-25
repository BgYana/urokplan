plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    alias(libs.plugins.kotlin.serialization)
    `java-library`
}

dependencies {
    api(project(":platform:contracts"))
    api(project(":platform:database")) // ServiceRuntime exposes DatabaseConfig and DatabaseHandle in its public API.
    api(libs.grpc.netty.shaded)
    api(libs.ktor.server.core)
    api(libs.ktor.server.netty)
    api(libs.ktor.server.content.negotiation)
    api(libs.ktor.server.status.pages)
    api(libs.ktor.serialization.json)
    implementation(libs.coroutines.core)
    implementation(libs.coroutines.guava)
    runtimeOnly(libs.logback)
}
