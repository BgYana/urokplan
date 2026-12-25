plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
}

dependencies {
    api(libs.exposed.core)
    api(libs.exposed.jdbc)
    api(libs.exposed.java.time)
    implementation(libs.hikari)
    implementation(libs.liquibase)
    runtimeOnly(libs.postgresql)

    testImplementation(platform(libs.junit.bom))
    testImplementation(kotlin("test"))
    testImplementation(libs.testcontainers.junit)
    testImplementation(libs.testcontainers.postgresql)
    testRuntimeOnly(libs.postgresql)
    testRuntimeOnly(libs.logback)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("api.version", "1.40")
}
