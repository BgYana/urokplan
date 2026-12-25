package urokplan.courses

import io.grpc.Server
import io.grpc.Status
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import io.grpc.stub.StreamObserver
import org.junit.jupiter.api.AfterAll
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance
import org.testcontainers.containers.PostgreSQLContainer
import urokplan.courses.application.AddEnrollmentCommand
import urokplan.courses.application.CreateCourseCommand
import urokplan.courses.application.CreateGroupCommand
import urokplan.courses.application.GroupOperationPendingException
import urokplan.courses.application.GroupScheduleUpdater
import urokplan.courses.domain.CourseFormat
import urokplan.courses.infrastructure.RecoverableGroupOperations
import urokplan.database.DatabaseConfig
import urokplan.database.DatabaseFactory
import urokplan.database.DatabaseHandle
import urokplan.identity.application.AccountReference
import urokplan.identity.application.IdentityApi
import urokplan.identity.domain.AccountRole
import urokplan.relationships.application.RelationshipsApi
import urokplan.rpc.Empty
import urokplan.rpc.GroupScheduleCommand
import urokplan.rpc.SchedulingRpcGrpc
import urokplan.transport.RpcClients
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class GroupOperationRecoveryTest {
    private val postgres = PostgreSQLContainer("postgres:17-alpine")
    private val teacher = AccountReference(UUID.randomUUID(), "teacher", "Teacher", setOf(AccountRole.TEACHER))
    private val student = AccountReference(UUID.randomUUID(), "student", "Student", setOf(AccountRole.STUDENT))
    private val blockAll = AtomicBoolean(true)
    private val unavailableGroups: MutableSet<UUID> = ConcurrentHashMap.newKeySet<UUID>()
    private val conflictingGroups: MutableSet<UUID> = ConcurrentHashMap.newKeySet<UUID>()
    private lateinit var database: DatabaseHandle
    private lateinit var server: Server
    private lateinit var clients: RpcClients
    private lateinit var clock: MutableClock
    private lateinit var module: CoursesModule
    private lateinit var recovery: RecoverableGroupOperations

    @BeforeAll
    fun startPostgres() = postgres.start()

    @AfterAll
    fun stopPostgres() = postgres.stop()

    @BeforeEach
    fun setUp() {
        blockAll.set(true)
        unavailableGroups.clear()
        conflictingGroups.clear()
        clock = MutableClock(Instant.parse("2026-01-01T00:00:00Z"))
        database =
            DatabaseFactory.start(
                DatabaseConfig(postgres.jdbcUrl, postgres.username, postgres.password, 3),
                "db/changelog/courses-master.yaml",
            )
        database.transaction {
            exec("TRUNCATE courses.group_operations, courses.group_memberships, courses.groups, courses.enrollments, courses.courses")
        }
        server =
            NettyServerBuilder
                .forPort(0)
                .addService(
                    object : SchedulingRpcGrpc.SchedulingRpcImplBase() {
                        override fun applyGroupChange(
                            request: GroupScheduleCommand,
                            observer: StreamObserver<Empty>,
                        ) {
                            val group = UUID.fromString(request.targetId)
                            when {
                                blockAll.get() || group in unavailableGroups -> observer.onError(Status.UNAVAILABLE.asRuntimeException())
                                group in conflictingGroups -> observer.onError(Status.ALREADY_EXISTS.withDescription("schedule_conflict").asRuntimeException())
                                else -> {
                                    observer.onNext(Empty.getDefaultInstance())
                                    observer.onCompleted()
                                }
                            }
                        }
                    },
                ).build()
                .start()
        clients = RpcClients(mapOf("scheduling" to "localhost:${server.port}"))
        val identity =
            object : IdentityApi {
                override fun findAccountByPublicId(publicId: String) = listOf(teacher, student).find { it.publicId == publicId }

                override fun findAccountsByIds(ids: Set<UUID>) = listOf(teacher, student).filter { it.id in ids }.associateBy { it.id }
            }
        val relationships =
            object : RelationshipsApi {
                override fun hasActiveLearningConnection(
                    teacherId: UUID,
                    studentId: UUID,
                ) = true

                override fun findActiveGuardianStudentIds(parentId: UUID) = emptySet<UUID>()
            }
        module = CoursesModule.create(database, identity, relationships, clock, UnusedUpdater, recoverableGroups = true)
        recovery = RecoverableGroupOperations(module.useCases, database, identity, clients, clock, startAutomatically = false)
    }

    @AfterEach
    fun tearDown() {
        recovery.close()
        clients.close()
        server.shutdownNow().awaitTermination(3, TimeUnit.SECONDS)
        database.close()
    }

    @Test
    fun `failure of the first command does not stop the rest of the batch`() {
        val first = pendingOperation()
        val second = pendingOperation()
        unavailableGroups.add(first.first)
        blockAll.set(false)
        clock.current = clock.current.plusSeconds(1)

        recovery.retryPending()

        assertEquals("PENDING", recovery.getOperation(teacher.id, first.second).status)
        val completed = recovery.getOperation(teacher.id, second.second)
        assertEquals("DONE", completed.status)
        assertNotNull(completed.membershipId)
        assertNotNull(completed.lastAttemptAt)
    }

    @Test
    fun `failed commands cannot occupy every batch and starve a later command`() {
        val first = pendingOperation()
        val second = pendingOperation()
        val third = pendingOperation()
        unavailableGroups.addAll(listOf(first.first, second.first))
        blockAll.set(false)
        clock.current = clock.current.plusSeconds(1)

        recovery.retryPending(batchSize = 2)
        assertEquals("PENDING", recovery.getOperation(teacher.id, third.second).status)
        clock.current = clock.current.plusSeconds(1)
        recovery.retryPending(batchSize = 2)

        assertEquals("DONE", recovery.getOperation(teacher.id, third.second).status)
        assertEquals("PENDING", recovery.getOperation(teacher.id, first.second).status)
        assertEquals("PENDING", recovery.getOperation(teacher.id, second.second).status)
    }

    @Test
    fun `a deferred business conflict is observable and does not stop other commands`() {
        val first = pendingOperation()
        val second = pendingOperation()
        conflictingGroups.add(first.first)
        blockAll.set(false)
        clock.current = clock.current.plusSeconds(1)

        recovery.retryPending()

        val rejected = recovery.getOperation(teacher.id, first.second)
        assertEquals("CONFLICT", rejected.status)
        assertEquals("schedule_conflict", rejected.errorCode)
        assertEquals(null, rejected.membershipId)
        assertEquals("DONE", recovery.getOperation(teacher.id, second.second).status)
        // A terminal rejection is not retried on the next pass.
        recovery.retryPending()
        assertEquals(rejected, recovery.getOperation(teacher.id, first.second))
    }

    private fun pendingOperation(): Pair<UUID, UUID> {
        clock.current = clock.current.plusSeconds(1)
        val course = module.useCases.createCourse(teacher.id, CreateCourseCommand("Group course", "Math", CourseFormat.GROUP, null))
        module.useCases.addEnrollment(teacher.id, course.id, AddEnrollmentCommand(student.publicId, 10000))
        val group = module.useCases.createGroup(teacher.id, CreateGroupCommand(course.id, "Group A", null))
        val pending = assertFailsWith<GroupOperationPendingException> { recovery.addGroupMember(teacher.id, group.id, student.publicId) }
        return group.id to pending.operationId
    }

    private class MutableClock(
        var current: Instant,
    ) : Clock() {
        override fun getZone(): ZoneId = ZoneId.of("UTC")

        override fun withZone(zone: ZoneId): Clock = this

        override fun instant(): Instant = current
    }

    private object UnusedUpdater : GroupScheduleUpdater {
        override fun addStudentToFutureLessons(
            groupId: UUID,
            studentId: UUID,
            priceMinor: Long,
        ): Unit = error("Use recovery")

        override fun removeStudentFromFutureLessons(
            groupId: UUID,
            studentId: UUID,
        ): Unit = error("Use recovery")

        override fun removeStudentFromCourseFutureGroupLessons(
            courseId: UUID,
            studentId: UUID,
        ): Unit = error("Use recovery")
    }
}
