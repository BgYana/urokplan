plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ktor)
}

dependencies {
    implementation(libs.coroutines.core)
    implementation(libs.kafka.clients)
    implementation(project(":platform:database"))
    implementation(project(":platform:transport"))
    testImplementation(project(":identity"))
    testImplementation(project(":relationships"))
    testImplementation(project(":courses"))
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
    exclude("**/ScheduleLoadingExperiment.class")
    systemProperty("api.version", "1.40")
}

tasks.register<Test>("scheduleLoadingExperiment") {
    description = "Compare sequential and concurrent schedule reads over real gRPC with controlled delays."
    group = "verification"
    testClassesDirs =
        sourceSets.test
            .get()
            .output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform()
    include("**/ScheduleLoadingExperiment.class")
    outputs.upToDateWhen { false }
    testLogging.showStandardStreams = true
}

application { mainClass.set("urokplan.scheduling.SchedulingApplicationKt") }
ktor { fatJar { archiveFileName.set("service.jar") } }
