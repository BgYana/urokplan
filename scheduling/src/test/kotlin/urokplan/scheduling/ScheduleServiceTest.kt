package urokplan.scheduling

import io.grpc.Status
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.server.routing.routing
import io.ktor.server.testing.testApplication
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Test
import urokplan.identity.application.AuthenticatedSession
import urokplan.identity.application.IdentityAuthentication
import urokplan.identity.domain.Account
import urokplan.identity.domain.AccountRole
import urokplan.scheduling.application.ScheduleReferenceReader
import urokplan.scheduling.http.schedulingRoutes
import urokplan.transport.http.configureHttp
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

class ScheduleServiceTest {
    @Test
    fun `list deduplicates reads preserves order and filters account batch by role`() =
        runBlocking {
            val fixture = ScheduleServiceFixture()
            for ((actor, visible) in listOf(fixture.teacher to setOf(fixture.student, fixture.otherStudent), fixture.student to setOf(fixture.student), fixture.parent to setOf(fixture.student))) {
                val requestedCourses = mutableListOf<UUID>()
                val accountBatches = mutableListOf<Set<UUID>>()
                val reader =
                    object : ScheduleReferenceReader {
                        override suspend fun findCourse(id: UUID) = ScheduleRpcFixture.course(id).also { requestedCourses += id }

                        override suspend fun findAccountsByIds(ids: Set<UUID>) = ids.associateWith(ScheduleRpcFixture::account).also { accountBatches += ids }
                    }
                val result = fixture.service(reader).listLessons(actor, fixture.now, fixture.now.plusSeconds(86400), null)
                assertEquals(fixture.lessons.map { it.id }, result.map { it.id })
                assertEquals(setOf(fixture.firstCourse, fixture.secondCourse), requestedCourses.toSet())
                assertEquals(2, requestedCourses.size)
                assertEquals(listOf(visible), accountBatches)
                result.forEach { lesson -> assertEquals(visible, lesson.participants.map { it.student.id }.toSet()) }
            }
        }

    @Test
    fun `real schedule route maps dependency failure and total timeout to 503 and 504`() {
        for (timeout in listOf(false, true)) {
            ScheduleRpcFixture(rpcTimeoutMillis = 60_000).use { rpc ->
                val fixture = ScheduleServiceFixture()
                testApplication {
                    val service = fixture.service(rpc.reader, if (timeout) 300 else 5_000)
                    application {
                        configureHttp { true }
                        routing { schedulingRoutes(service, authentication(fixture)) }
                    }
                    withTimeout(10_000.milliseconds) {
                        val response = async { client.get("/api/lessons?from=2026-01-01T00:00:00Z&to=2026-01-02T00:00:00Z") { bearerAuth("token") } }
                        val courses = List(2) { rpc.courseCalls.receive() }
                        val accounts = rpc.accountCalls.receive()
                        if (!timeout) accounts.fail(Status.INTERNAL)
                        val result = response.await()
                        assertEquals(if (timeout) HttpStatusCode.GatewayTimeout else HttpStatusCode.ServiceUnavailable, result.status)
                        val code =
                            Json
                                .parseToJsonElement(result.bodyAsText())
                                .jsonObject
                                .getValue("code")
                                .jsonPrimitive.content
                        assertEquals(if (timeout) "dependency_timeout" else "dependency_unavailable", code)
                        courses.forEach { it.cancelled.await() }
                        if (timeout) accounts.cancelled.await()
                    }
                }
            }
        }
    }

    private fun authentication(fixture: ScheduleServiceFixture) =
        object : IdentityAuthentication {
            override fun resolveSession(token: String) = AuthenticatedSession(UUID.randomUUID(), Account(fixture.teacher, "teacher", "teacher", "Teacher", setOf(AccountRole.TEACHER), fixture.now))
        }
}
