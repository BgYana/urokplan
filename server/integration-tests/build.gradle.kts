plugins {
    alias(libs.plugins.kotlin.jvm)
    id("urokplan.jvm-conventions")
    alias(libs.plugins.kotlin.serialization)
}

dependencies {
    testImplementation(project(":platform:transport"))
    testImplementation(project(":identity"))
    testImplementation(project(":relationships"))
    testImplementation(project(":courses"))
    testImplementation(project(":scheduling"))
    testImplementation(project(":billing"))
    testImplementation(project(":learning"))
    testImplementation(libs.ktor.server.swagger)

    testImplementation(libs.ktor.server.test.host)
    testImplementation(kotlin("test"))
    testImplementation(libs.testcontainers.postgresql)
    testImplementation(libs.testcontainers.kafka)
    testImplementation(libs.kafka.clients)
    testRuntimeOnly(libs.logback)
}

tasks.test {
    useJUnitPlatform()
    systemProperty("api.version", "1.40")
    val services = listOf("identity", "relationships", "courses", "scheduling", "billing", "learning")
    val serviceJarTasks = services.map { project(":$it").tasks.named<Jar>("shadowJar") }
    dependsOn(serviceJarTasks)
    inputs.files(serviceJarTasks.map { it.flatMap { jar -> jar.archiveFile } })
    systemProperty("service.jar.root", rootProject.projectDir.absolutePath)
}
