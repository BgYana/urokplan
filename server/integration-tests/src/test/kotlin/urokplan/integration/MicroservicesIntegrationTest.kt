package urokplan.integration

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.apache.kafka.clients.admin.AdminClient
import org.apache.kafka.clients.admin.NewTopic
import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.junit.jupiter.api.Test
import org.testcontainers.containers.PostgreSQLContainer
import org.testcontainers.kafka.KafkaContainer
import org.testcontainers.utility.DockerImageName
import urokplan.billing.BillingModule
import urokplan.billing.http.billingRoutes
import urokplan.billing.http.mockPaymentRoutes
import urokplan.billing.infrastructure.AttendanceConsumer
import urokplan.courses.CoursesModule
import urokplan.courses.application.GroupScheduleUpdater
import urokplan.courses.http.courseRoutes
import urokplan.courses.http.groupOperationRoutes
import urokplan.courses.infrastructure.RecoverableGroupOperations
import urokplan.database.DatabaseConfig
import urokplan.identity.IdentityModule
import urokplan.identity.http.identityRoutes
import urokplan.learning.LearningModule
import urokplan.learning.http.learningRoutes
import urokplan.relationships.RelationshipsModule
import urokplan.relationships.http.relationshipRoutes
import urokplan.rpc.AttendanceEvent
import urokplan.scheduling.SchedulingModule
import urokplan.scheduling.http.schedulingRoutes
import urokplan.scheduling.infrastructure.AttendanceOutbox
import urokplan.scheduling.infrastructure.AttendancePublisher
import urokplan.scheduling.infrastructure.GroupCommandHandler
import urokplan.transport.DependencyException
import urokplan.transport.KafkaSettings
import urokplan.transport.RpcClients
import urokplan.transport.ServiceRuntime
import urokplan.transport.servers.coursesRpc
import urokplan.transport.servers.identityRpc
import urokplan.transport.servers.relationshipsRpc
import urokplan.transport.servers.schedulingRpc
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.sql.DriverManager
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class MicroservicesIntegrationTest {
    private val http: HttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
    private val runtimes = linkedMapOf<String, ServiceRuntime>()
    private val ports = mutableMapOf<String, Int>()
    private val allocatedPorts = mutableSetOf<Int>()

    @Test
    fun `six isolated databases grpc business flow and reliable kafka recalculation`() {
        PostgreSQLContainer("postgres:17-alpine").use { postgres ->
            KafkaContainer(DockerImageName.parse("apache/kafka:3.9.1")).use { kafka ->
                postgres.start()
                kafka.start()
                AdminClient.create(mapOf("bootstrap.servers" to kafka.bootstrapServers)).use {
                    it.createTopics(listOf(NewTopic(KafkaSettings.ATTENDANCE_TOPIC, 1, 1))).all().get()
                }
                try {
                    val names = listOf("identity", "relationships", "courses", "scheduling", "billing", "learning")
                    val rpcPorts = names.associateWith { freePort() }
                    val addresses = rpcPorts.mapValues { "localhost:${it.value}" }
                    names.forEach { name ->
                        DriverManager.getConnection(postgres.jdbcUrl, postgres.username, postgres.password).use { connection ->
                            connection.createStatement().use {
                                it.execute("CREATE USER $name WITH PASSWORD '$name'")
                                it.execute("CREATE DATABASE ${name}_db OWNER $name")
                                it.execute("REVOKE CONNECT ON DATABASE ${name}_db FROM PUBLIC")
                            }
                        }
                        ports[name] = freePort()
                        runtimes[name] =
                            ServiceRuntime(
                                name,
                                DatabaseConfig("jdbc:postgresql://${postgres.host}:${postgres.firstMappedPort}/${name}_db", name, name, 3),
                                ports.getValue(name),
                                rpcPorts.getValue(name),
                                RpcClients(addresses),
                            )
                    }
                    val clock = TestClock(Instant.parse("2026-01-01T00:00:00Z"))
                    val identity = runtime("identity")
                    val identityModule = IdentityModule.create(identity.database, clock)
                    identity.start(listOf(identityRpc(identityModule.api, identityModule.authentication))) {
                        identityRoutes(identityModule.useCases, identityModule.authentication)
                    }
                    val relationships = runtime("relationships")
                    val relationshipModule = RelationshipsModule.create(relationships.database, relationships.clients.identity, clock)
                    relationships.start(listOf(relationshipsRpc(relationshipModule.api))) {
                        relationshipRoutes(relationshipModule.useCases, relationships.clients.authentication)
                    }
                    val scheduling = runtime("scheduling")
                    val schedulingModule =
                        SchedulingModule.create(
                            scheduling.database,
                            scheduling.clients.identity,
                            scheduling.clients.relationships,
                            scheduling.clients.courses,
                            AttendanceOutbox(clock),
                            clock,
                            scheduling.clients.scheduleReferences,
                        )
                    val commands = GroupCommandHandler(scheduling.database, SchedulingModule.createGroupScheduleUpdater(scheduling.database, clock))
                    val loseGroupResponse = AtomicBoolean(false)
                    scheduling.start(
                        listOf(
                            schedulingRpc(schedulingModule.api) { command ->
                                commands.apply(command)
                                if (loseGroupResponse.compareAndSet(true, false)) throw DependencyException("simulated_lost_response")
                            },
                        ),
                    ) {
                        schedulingRoutes(schedulingModule.useCases, scheduling.clients.authentication)
                    }
                    val courses = runtime("courses")
                    val courseModule = CoursesModule.create(courses.database, courses.clients.identity, courses.clients.relationships, clock, UnusedGroupUpdater, recoverableGroups = true)
                    val groups = courses.manage(RecoverableGroupOperations(courseModule.useCases, courses.database, courses.clients.identity, courses.clients, clock))
                    courses.start(listOf(coursesRpc(courseModule.api))) {
                        courseRoutes(groups, courses.clients.authentication)
                        groupOperationRoutes(groups, courses.clients.authentication)
                    }
                    val billing = runtime("billing")
                    val billingModule = BillingModule.create(billing.database, billing.clients.identity, billing.clients.relationships, billing.clients.courses, billing.clients.scheduling, clock)
                    val consumer = billing.manage(AttendanceConsumer(billing.database, clock, kafka.bootstrapServers, "test-${UUID.randomUUID()}"))
                    billing.start {
                        billingRoutes(billingModule.useCases, billing.clients.authentication)
                        mockPaymentRoutes(billingModule.mockPayments!!)
                    }
                    val learning = runtime("learning")
                    val learningModule = LearningModule.create(learning.database, learning.clients.identity, learning.clients.relationships, learning.clients.courses, learning.clients.scheduling, clock)
                    learning.start { learningRoutes(learningModule.useCases, learning.clients.authentication) }

                    // Database isolation is real: no service has the other services' tables.
                    names.forEach { name ->
                        runtime(name).database.transaction {
                            exec("SELECT COUNT(DISTINCT table_schema) FROM information_schema.tables WHERE table_schema IN ('identity','relationships','courses','scheduling','billing','learning')") { rows ->
                                rows.next()
                                assertEquals(1, rows.getInt(1))
                            }
                        }
                    }
                    request("identity", "POST", "/api/auth/register", """{"login":"teacher","displayName":"Teacher","password":"strong-password","roles":["TEACHER"]}""", expected = 201)
                    val student = request("identity", "POST", "/api/auth/register", """{"login":"student","displayName":"Student","password":"strong-password","roles":["STUDENT"]}""", expected = 201)
                    val teacherToken = request("identity", "POST", "/api/auth/login", """{"login":"teacher","password":"strong-password"}""").text("accessToken")
                    val studentToken = request("identity", "POST", "/api/auth/login", """{"login":"student","password":"strong-password"}""").text("accessToken")
                    val studentPublicId = student.text("publicId")
                    val studentId =
                        courses.clients.identity
                            .findAccountByPublicId(studentPublicId)!!
                            .id
                            .toString()
                    request("courses", "GET", "/api/courses", token = "invalid", expected = 401)
                    val connection = request("relationships", "POST", "/api/learning-connections/requests", """{"targetPublicId":"$studentPublicId","actingAs":"TEACHER"}""", teacherToken, 201)
                    request("relationships", "POST", "/api/learning-connections/requests/${connection.text("id")}/accept", token = studentToken)
                    val courseId = request("courses", "POST", "/api/courses", """{"title":"Math","subject":"Math","format":"INDIVIDUAL"}""", teacherToken, 201).text("id")
                    request("courses", "POST", "/api/courses/$courseId/enrollments", """{"studentPublicId":"$studentPublicId","priceMinor":10000}""", teacherToken, 201)
                    val lessonId = request("scheduling", "POST", "/api/lessons", """{"courseId":"$courseId","startsAt":"2026-01-02T10:00:00Z","durationMinutes":60,"participants":[{"studentPublicId":"$studentPublicId"}]}""", teacherToken, 201).text("id")
                    // The REST list uses the suspend reader over real courses/identity gRPC.
                    val scheduleResponse =
                        http.send(
                            HttpRequest
                                .newBuilder(URI("http://localhost:${ports.getValue("scheduling")}/api/lessons?from=2026-01-01T00:00:00Z&to=2026-01-03T00:00:00Z"))
                                .timeout(Duration.ofSeconds(10))
                                .header("Authorization", "Bearer $teacherToken")
                                .GET()
                                .build(),
                            HttpResponse.BodyHandlers.ofString(),
                        )
                    assertEquals(200, scheduleResponse.statusCode(), scheduleResponse.body())
                    val schedule = Json.parseToJsonElement(scheduleResponse.body()).jsonArray
                    assertEquals(lessonId, schedule.single().jsonObject.text("id"))
                    request("scheduling", "POST", "/api/lessons", """{"courseId":"$courseId","startsAt":"2026-01-02T10:00:00Z","durationMinutes":60,"participants":[{"studentPublicId":"$studentPublicId"}]}""", teacherToken, 409)
                    val groupCourse = request("courses", "POST", "/api/courses", """{"title":"Group","subject":"Math","format":"GROUP"}""", teacherToken, 201).text("id")
                    request("courses", "POST", "/api/courses/$groupCourse/enrollments", """{"studentPublicId":"$studentPublicId","priceMinor":10000}""", teacherToken, 201)
                    val groupId = request("courses", "POST", "/api/groups", """{"courseId":"$groupCourse","name":"Group A"}""", teacherToken, 201).text("id")
                    request("courses", "POST", "/api/groups/$groupId/members", """{"studentPublicId":"$studentPublicId"}""", teacherToken, 201)
                    val missingGroup = request("scheduling", "POST", "/api/lessons", """{"courseId":"$groupCourse","startsAt":"2026-01-04T10:00:00Z","durationMinutes":60,"participants":[{"studentPublicId":"$studentPublicId"}]}""", teacherToken, 400)
                    assertEquals("group_required", missingGroup.text("code"))
                    val groupLesson = request("scheduling", "POST", "/api/lessons", """{"courseId":"$groupCourse","groupId":"$groupId","startsAt":"2026-01-04T10:00:00Z","durationMinutes":60}""", teacherToken, 201).text("id")
                    request("courses", "DELETE", "/api/groups/$groupId/members/$studentPublicId", token = teacherToken, expected = 204)
                    request("identity", "POST", "/api/auth/register", """{"login":"teacher2","displayName":"Teacher Two","password":"strong-password","roles":["TEACHER"]}""", expected = 201)
                    val secondToken = request("identity", "POST", "/api/auth/login", """{"login":"teacher2","password":"strong-password"}""").text("accessToken")
                    val secondConnection = request("relationships", "POST", "/api/learning-connections/requests", """{"targetPublicId":"$studentPublicId","actingAs":"TEACHER"}""", secondToken, 201).text("id")
                    request("relationships", "POST", "/api/learning-connections/requests/$secondConnection/accept", token = studentToken)
                    val otherCourse = request("courses", "POST", "/api/courses", """{"title":"Other Math","subject":"Math","format":"INDIVIDUAL"}""", secondToken, 201).text("id")
                    request("courses", "POST", "/api/courses/$otherCourse/enrollments", """{"studentPublicId":"$studentPublicId","priceMinor":10000}""", secondToken, 201)
                    val conflictingLesson = request("scheduling", "POST", "/api/lessons", """{"courseId":"$otherCourse","startsAt":"2026-01-04T10:00:00Z","durationMinutes":60,"participants":[{"studentPublicId":"$studentPublicId"}]}""", secondToken, 201).text("id")
                    val conflict = request("courses", "POST", "/api/groups/$groupId/members", """{"studentPublicId":"$studentPublicId"}""", teacherToken, 409)
                    assertEquals("schedule_conflict", conflict.text("code"))
                    assertEquals(0, countWhere("courses", "courses.group_memberships", "group_id='$groupId' AND status='ACTIVE'"))
                    request("scheduling", "POST", "/api/lessons/$conflictingLesson/cancel", """{"scope":"THIS"}""", secondToken)
                    // Scheduling commits but the reply is lost. Recreate the recovery worker as after a courses restart.
                    groups.close()
                    loseGroupResponse.set(true)
                    val accepted = request("courses", "POST", "/api/groups/$groupId/members", """{"studentPublicId":"$studentPublicId"}""", teacherToken, 202)
                    val statusUrl = accepted.text("statusUrl")
                    assertEquals("/api/group-operations/${accepted.text("operationId")}", statusUrl)
                    val pending = request("courses", "GET", statusUrl, token = teacherToken)
                    assertEquals("PENDING", pending.text("status"))
                    assertEquals(groupCourse, pending.text("courseId"))
                    request("courses", "GET", statusUrl, token = studentToken, expected = 404)
                    request("courses", "GET", statusUrl, token = secondToken, expected = 404)
                    request("courses", "GET", statusUrl, expected = 401)
                    request("courses", "GET", "/api/group-operations/${UUID.randomUUID()}", token = teacherToken, expected = 404)
                    request("courses", "GET", "/api/group-operations/invalid", token = teacherToken, expected = 400)
                    assertEquals(1, countWhere("courses", "courses.group_operations", "status='PENDING'"))
                    val restoredGroups = courses.manage(RecoverableGroupOperations(courseModule.useCases, courses.database, courses.clients.identity, courses.clients, clock))
                    await { countWhere("courses", "courses.group_operations", "status='PENDING'") == 0 }
                    assertEquals(1, countWhere("courses", "courses.group_memberships", "group_id='$groupId' AND status='ACTIVE'"))
                    assertEquals(1, countWhere("scheduling", "scheduling.lesson_participants", "lesson_id='$groupLesson'"))
                    val completed = request("courses", "GET", statusUrl, token = teacherToken)
                    assertEquals("DONE", completed.text("status"))
                    assertTrue(completed.text("membershipId").isNotBlank())
                    restoredGroups.close()
                    val manualRecovery =
                        courses.manage(
                            RecoverableGroupOperations(
                                courseModule.useCases,
                                courses.database,
                                courses.clients.identity,
                                courses.clients,
                                clock,
                                startAutomatically = false,
                            ),
                        )
                    // DELETE routes normally return 204, but must also preserve the accepted-operation receipt.
                    loseGroupResponse.set(true)
                    val removal = request("courses", "DELETE", "/api/groups/$groupId/members/$studentPublicId", token = teacherToken, expected = 202)
                    val removalUrl = removal.text("statusUrl")
                    assertEquals("REMOVE_GROUP", request("courses", "GET", removalUrl, token = teacherToken).text("kind"))
                    manualRecovery.retryPending()
                    assertEquals("DONE", request("courses", "GET", removalUrl, token = teacherToken).text("status"))
                    assertEquals(0, countWhere("scheduling", "scheduling.lesson_participants", "lesson_id='$groupLesson'"))
                    loseGroupResponse.set(true)
                    val enrollmentRemoval = request("courses", "DELETE", "/api/courses/$groupCourse/enrollments/$studentPublicId", token = teacherToken, expected = 202)
                    val enrollmentRemovalUrl = enrollmentRemoval.text("statusUrl")
                    assertEquals("REMOVE_COURSE", request("courses", "GET", enrollmentRemovalUrl, token = teacherToken).text("kind"))
                    manualRecovery.retryPending()
                    assertEquals("DONE", request("courses", "GET", enrollmentRemovalUrl, token = teacherToken).text("status"))
                    assertEquals(0, countWhere("courses", "courses.enrollments", "course_id='$groupCourse' AND status='ACTIVE'"))
                    val payment = request("billing", "POST", "/api/payments", """{"courseId":"$courseId","studentPublicId":"$studentPublicId","units":2}""", studentToken, 201)
                    request("billing", "POST", "/api/mock-payments/${payment.text("providerPaymentId")}/result", """{"outcome":"SUCCESS"}""")
                    request("billing", "POST", "/api/mock-payments/${payment.text("providerPaymentId")}/result", """{"outcome":"SUCCESS"}""")
                    clock.current = Instant.parse("2026-01-03T00:00:00Z")
                    request("learning", "PUT", "/api/lessons/$lessonId/participants/$studentPublicId/assessment", """{"score":8,"comment":"Good"}""", teacherToken)

                    // Publisher is deliberately stopped: the REST transaction must still persist the outbox.
                    request("scheduling", "PUT", "/api/lessons/$lessonId/participants/$studentPublicId/attendance", """{"status":"PRESENT"}""", teacherToken)
                    assertEquals(1, sqlCount("scheduling", "scheduling.attendance_outbox"))
                    assertEquals(0, sqlCount("billing", "billing.processed_events"))
                    // An unreachable broker must not mark the event published or roll back attendance.
                    AttendancePublisher(scheduling.database, "localhost:${freePort()}", startAutomatically = false).use { unavailable ->
                        assertFails { unavailable.publishBatch() }
                    }
                    assertEquals(1, countWhere("scheduling", "scheduling.attendance_outbox", "published=false"))
                    var publisher = AttendancePublisher(scheduling.database, kafka.bootstrapServers)
                    try {
                        await { sqlCount("billing", "billing.processed_events") == 1 }
                        assertEquals(1, balance(courseId, studentId)) // No getSummary(): only consumer can apply the event.
                        val firstEvent =
                            scheduling.database.transaction {
                                exec("SELECT payload FROM scheduling.attendance_outbox ORDER BY sequence LIMIT 1") { rows ->
                                    rows.next()
                                    AttendanceEvent.parseFrom(rows.getBytes(1))
                                }!!
                            }
                        val ledgerBeforeDuplicate = sqlCount("billing", "billing.ledger_entries")
                        KafkaProducer<String, ByteArray>(KafkaSettings.producer(kafka.bootstrapServers)).use {
                            it.send(ProducerRecord(KafkaSettings.ATTENDANCE_TOPIC, "$courseId:$studentId", firstEvent.toByteArray())).get()
                        }
                        // A newer gRPC snapshot can overtake Kafka. An older event must not undo its refund.
                        publisher.close()
                        request("scheduling", "PUT", "/api/lessons/$lessonId/participants/$studentPublicId/attendance", """{"status":"EXCUSED_ABSENCE"}""", teacherToken)
                        request("billing", "GET", "/api/courses/$courseId/students/$studentPublicId/payment-summary", token = studentToken)
                        assertEquals(1, sqlCount("billing", "billing.processed_events"))
                        assertEquals(2, balance(courseId, studentId))
                        KafkaProducer<String, ByteArray>(KafkaSettings.producer(kafka.bootstrapServers)).use {
                            val stale = firstEvent.toBuilder().setEventId(UUID.randomUUID().toString()).build()
                            it.send(ProducerRecord(KafkaSettings.ATTENDANCE_TOPIC, "$courseId:$studentId", stale.toByteArray())).get()
                        }
                        await { sqlCount("billing", "billing.processed_events") == 2 }
                        assertEquals(2, balance(courseId, studentId))
                        publisher = AttendancePublisher(scheduling.database, kafka.bootstrapServers)
                        await { sqlCount("billing", "billing.processed_events") == 3 }
                        assertEquals(2, balance(courseId, studentId))
                        assertEquals(ledgerBeforeDuplicate + 1, sqlCount("billing", "billing.ledger_entries"))
                        assertTrue(consumer.isHealthy())
                    } finally {
                        publisher.close()
                    }

                    // Identity transport failure must be 503 rather than 401 or an empty successful response.
                    identity.close()
                    val started = System.nanoTime()
                    request("courses", "GET", "/api/courses", token = teacherToken, expected = 503)
                    assertTrue(Duration.ofNanos(System.nanoTime() - started) < Duration.ofSeconds(5))
                    // The schema named after its DB user now exists. Restart must reuse public migration history.
                    ServiceRuntime(
                        "identity",
                        DatabaseConfig("jdbc:postgresql://${postgres.host}:${postgres.firstMappedPort}/identity_db", "identity", "identity", 3),
                        ports.getValue("identity"),
                        rpcPorts.getValue("identity"),
                        RpcClients(addresses),
                    ).use { restarted ->
                        val restored = IdentityModule.create(restarted.database, clock)
                        restarted.start(listOf(identityRpc(restored.api, restored.authentication))) {
                            identityRoutes(restored.useCases, restored.authentication)
                        }
                        request("identity", "GET", "/api/me", token = teacherToken)
                        await { runCatching { request("courses", "GET", "/api/courses", token = teacherToken) }.isSuccess }
                    }
                } finally {
                    runtimes.values
                        .toList()
                        .asReversed()
                        .forEach { it.close() }
                    runtimes.clear()
                }
            }
        }
    }

    private fun runtime(name: String) = runtimes.getValue(name)

    private fun freePort(): Int {
        while (true) {
            val port = ServerSocket(0).use { it.localPort }
            if (allocatedPorts.add(port)) return port
        }
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun request(
        service: String,
        method: String,
        path: String,
        body: String? = null,
        token: String? = null,
        expected: Int = 200,
    ): JsonObject {
        val builder =
            HttpRequest
                .newBuilder(URI("http://localhost:${ports.getValue(service)}$path"))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "application/json")
        token?.let { builder.header("Authorization", "Bearer $it") }
        val response = http.send(builder.method(method, body?.let(HttpRequest.BodyPublishers::ofString) ?: HttpRequest.BodyPublishers.noBody()).build(), HttpResponse.BodyHandlers.ofString())
        assertEquals(expected, response.statusCode(), "$method $path: ${response.body()}")
        val result = if (response.body().isBlank()) JsonObject(emptyMap()) else Json.parseToJsonElement(response.body()) as? JsonObject ?: JsonObject(emptyMap())
        if (response.statusCode() == 202) {
            assertEquals(result.text("statusUrl"), response.headers().firstValue("Location").orElseThrow())
            assertEquals("1", response.headers().firstValue("Retry-After").orElseThrow())
        }
        return result
    }

    private fun sqlCount(
        service: String,
        table: String,
    ): Int =
        runtime(service).database.transaction {
            exec("SELECT COUNT(*) FROM $table") { rows ->
                rows.next()
                rows.getInt(1)
            }!!
        }

    private fun countWhere(
        service: String,
        table: String,
        condition: String,
    ): Int =
        runtime(service).database.transaction {
            exec("SELECT COUNT(*) FROM $table WHERE $condition") { rows ->
                rows.next()
                rows.getInt(1)
            }!!
        }

    private fun balance(
        courseId: String,
        studentId: String,
    ): Int =
        runtime("billing").database.transaction {
            exec("SELECT available_units FROM billing.balances WHERE course_id='$courseId' AND student_account_id='$studentId'") { rows ->
                rows.next()
                rows.getInt(1)
            }!!
        }

    private fun await(condition: () -> Boolean) {
        val deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos()
        while (!condition()) {
            check(System.nanoTime() < deadline) { "Timed out waiting for Kafka processing" }
            Thread.sleep(100)
        }
    }

    private class TestClock(
        @Volatile var current: Instant,
    ) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")

        override fun withZone(zone: ZoneId): Clock = this

        override fun instant(): Instant = current
    }

    private object UnusedGroupUpdater : GroupScheduleUpdater {
        override fun addStudentToFutureLessons(
            groupId: UUID,
            studentId: UUID,
            priceMinor: Long,
        ): Unit = error("Use recoverable operation")

        override fun removeStudentFromFutureLessons(
            groupId: UUID,
            studentId: UUID,
        ): Unit = error("Use recoverable operation")

        override fun removeStudentFromCourseFutureGroupLessons(
            courseId: UUID,
            studentId: UUID,
        ): Unit = error("Use recoverable operation")
    }
}
