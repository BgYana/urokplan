plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
}

dependencies {
    implementation(project(":platform:transport"))
    implementation(libs.ktor.server.swagger)
    implementation(project(":platform:database"))
    implementation(libs.argon2)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.ktor.server.test.host)
    testImplementation(libs.ktor.server.content.negotiation)
    testImplementation(libs.ktor.client.content.negotiation)
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.postgresql)
    testRuntimeOnly(libs.logback)
}

application { mainClass.set("urokplan.identity.IdentityApplicationKt") }
ktor { fatJar { archiveFileName.set("service.jar") } }

tasks.test {
    useJUnitPlatform()
    systemProperty("api.version", "1.40")
}
