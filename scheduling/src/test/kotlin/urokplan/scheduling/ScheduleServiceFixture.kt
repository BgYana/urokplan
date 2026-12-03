package urokplan.scheduling

import urokplan.courses.application.CoursesApi
import urokplan.database.TransactionRunner
import urokplan.identity.application.IdentityApi
import urokplan.relationships.application.RelationshipsApi
import urokplan.scheduling.application.AttendanceBillingUpdater
import urokplan.scheduling.application.LessonReference
import urokplan.scheduling.application.ParticipantReference
import urokplan.scheduling.application.ScheduleDetailsLoader
import urokplan.scheduling.application.ScheduleReferenceReader
import urokplan.scheduling.application.SchedulingRepository
import urokplan.scheduling.application.SchedulingService
import urokplan.scheduling.domain.AttendanceStatus
import urokplan.scheduling.domain.Lesson
import urokplan.scheduling.domain.LessonParticipant
import urokplan.scheduling.domain.LessonStatus
import java.lang.reflect.Proxy
import java.time.Clock
import java.time.Instant
import java.util.UUID
import kotlin.test.assertFalse

internal class ScheduleServiceFixture {
    val teacher = ScheduleRpcFixture.teacherId
    val student: UUID = UUID.randomUUID()
    val otherStudent: UUID = UUID.randomUUID()
    val parent: UUID = UUID.randomUUID()
    val firstCourse: UUID = UUID.randomUUID()
    val secondCourse: UUID = UUID.randomUUID()
    val now: Instant = Instant.parse("2026-01-01T00:00:00Z")
    val lessons = listOf(lesson(firstCourse, 1), lesson(secondCourse, 2), lesson(firstCourse, 3))
    private var inTransaction = false

    fun service(
        reader: ScheduleReferenceReader,
        timeoutMillis: Long = 5_000,
    ): SchedulingService =
        SchedulingService(
            object : TransactionRunner {
                override fun <T> inTransaction(block: () -> T): T {
                    inTransaction = true
                    return try {
                        block()
                    } finally {
                        inTransaction = false
                    }
                }
            },
            port<SchedulingRepository> { method, args ->
                when (method) {
                    "listLessons" -> lessons
                    "findParticipants" -> listOf(student, otherStudent).map { LessonParticipant(args[0] as UUID, it, 100, AttendanceStatus.UNKNOWN) }
                    else -> error("Unexpected repository call: $method")
                }
            },
            port<IdentityApi>(),
            port<RelationshipsApi> { method, args ->
                check(method == "findActiveGuardianStudentIds")
                if (args[0] == parent) setOf(student) else emptySet<UUID>()
            },
            port<CoursesApi>(),
            object : AttendanceBillingUpdater {
                override fun attendanceChanged(
                    lesson: LessonReference,
                    participant: ParticipantReference,
                ) = Unit
            },
            Clock.systemUTC(),
            ScheduleDetailsLoader(
                object : ScheduleReferenceReader {
                    override suspend fun findCourse(id: UUID) = reader.findCourse(id).also { assertFalse(inTransaction) }

                    override suspend fun findAccountsByIds(ids: Set<UUID>) = reader.findAccountsByIds(ids).also { assertFalse(inTransaction) }
                },
                timeoutMillis,
            ),
        )

    private fun lesson(
        course: UUID,
        offset: Long,
    ) = Lesson(UUID.randomUUID(), null, course, teacher, null, now.plusSeconds(offset * 3600), now.plusSeconds(offset * 3600 + 1800), LessonStatus.SCHEDULED, null, now, now)

    // Fail on unrelated ports: a list read must use only its injected async reader.
    private inline fun <reified T> port(noinline call: (String, Array<out Any?>) -> Any? = { name, _ -> error("Unexpected call: $name") }): T = Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { _, method, args -> call(method.name, args ?: emptyArray()) } as T
}
