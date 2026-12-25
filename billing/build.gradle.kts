plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
}

dependencies {
    implementation(libs.kafka.clients)
    implementation(project(":platform:database"))
    implementation(project(":platform:transport"))
    testImplementation(project(":identity"))
    testImplementation(project(":relationships"))
    testImplementation(project(":courses"))
    testImplementation(project(":scheduling"))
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

tasks.test {
    useJUnitPlatform()
    systemProperty("api.version", "1.40")
}

application { mainClass.set("urokplan.billing.BillingApplicationKt") }
ktor { fatJar { archiveFileName.set("service.jar") } }
