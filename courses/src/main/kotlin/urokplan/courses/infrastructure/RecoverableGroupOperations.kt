package urokplan.courses.infrastructure

import io.grpc.Status
import io.grpc.StatusRuntimeException
import org.jetbrains.exposed.sql.ResultRow
import org.jetbrains.exposed.sql.SortOrder
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import org.slf4j.LoggerFactory
import urokplan.courses.application.CourseErrorKind
import urokplan.courses.application.CourseException
import urokplan.courses.application.CourseUseCases
import urokplan.courses.application.GroupMemberView
import urokplan.courses.application.GroupOperationPendingException
import urokplan.courses.application.GroupOperationQueries
import urokplan.courses.application.GroupOperationView
import urokplan.courses.domain.GroupMembership
import urokplan.courses.domain.ParticipationStatus
import urokplan.database.TransactionRunner
import urokplan.identity.application.IdentityApi
import urokplan.rpc.GroupScheduleCommand
import urokplan.rpc.SchedulingRpcGrpc
import urokplan.transport.DependencyException
import urokplan.transport.PollingWorker
import urokplan.transport.RpcClients
import java.sql.SQLException
import java.time.Clock
import java.util.UUID
import java.util.concurrent.TimeUnit

class RecoverableGroupOperations(
    private val delegate: CourseUseCases,
    private val transactions: TransactionRunner,
    private val identity: IdentityApi,
    private val clients: RpcClients,
    private val clock: Clock,
    startAutomatically: Boolean = true,
) : CourseUseCases by delegate,
    GroupOperationQueries,
    AutoCloseable {
    private val repository = ExposedCourseRepository()
    private val logger = LoggerFactory.getLogger(javaClass)
    private val worker = if (startAutomatically) PollingWorker("group-operations") { retryPending() } else null

    fun retryPending(batchSize: Int = 25) {
        require(batchSize > 0)
        val pending =
            transactions.inTransaction {
                GroupOperationsTable
                    .selectAll()
                    .where { GroupOperationsTable.status eq "PENDING" }
                    .orderBy(
                        GroupOperationsTable.lastAttemptAt to SortOrder.ASC_NULLS_FIRST,
                        GroupOperationsTable.createdAt to SortOrder.ASC,
                        GroupOperationsTable.id to SortOrder.ASC,
                    ).limit(batchSize)
                    .map { it[GroupOperationsTable.id] }
            }
        pending.forEach { id ->
            if (Thread.currentThread().isInterrupted) return
            try {
                execute(id)
            } catch (failure: Exception) {
                logger.warn("Group operation {} failed; continuing with the remaining operations", id, failure)
            }
        }
    }

    override fun addGroupMember(
        actorId: UUID,
        groupId: UUID,
        studentPublicId: String,
    ): GroupMemberView {
        val student = identity.findAccountByPublicId(studentPublicId) ?: fail("account_not_found", CourseErrorKind.NOT_FOUND)
        val operation = prepare(actorId, "ADD", groupId, student.id)
        return executeForRequest(operation) {
            transactions.inTransaction {
                val row = operation(operation)
                GroupMemberView(row[GroupOperationsTable.membershipId], student, row[GroupOperationsTable.createdAt])
            }
        }
    }

    override fun removeGroupMember(
        actorId: UUID,
        groupId: UUID,
        studentPublicId: String,
    ) {
        val student = identity.findAccountByPublicId(studentPublicId) ?: fail("account_not_found", CourseErrorKind.NOT_FOUND)
        executeForRequest(prepare(actorId, "REMOVE_GROUP", groupId, student.id)) {}
    }

    override fun removeEnrollment(
        actorId: UUID,
        courseId: UUID,
        studentPublicId: String,
    ) {
        val student = identity.findAccountByPublicId(studentPublicId) ?: fail("account_not_found", CourseErrorKind.NOT_FOUND)
        executeForRequest(prepare(actorId, "REMOVE_COURSE", courseId, student.id)) {}
    }

    override fun getOperation(
        actorId: UUID,
        operationId: UUID,
    ): GroupOperationView =
        transactions.inTransaction {
            val row =
                GroupOperationsTable.selectAll().where { GroupOperationsTable.id eq operationId }.singleOrNull()
                    ?: fail("group_operation_not_found", CourseErrorKind.NOT_FOUND)
            val course = repository.findCourse(row[GroupOperationsTable.courseId])
            if (course?.teacherAccountId != actorId) fail("group_operation_not_found", CourseErrorKind.NOT_FOUND)
            val status = row[GroupOperationsTable.status]
            GroupOperationView(
                operationId,
                row[GroupOperationsTable.courseId],
                row[GroupOperationsTable.kind],
                status,
                row[GroupOperationsTable.createdAt],
                row[GroupOperationsTable.lastAttemptAt],
                if (status == "DONE" && row[GroupOperationsTable.kind] == "ADD") row[GroupOperationsTable.membershipId] else null,
                if (status == "CONFLICT") "schedule_conflict" else null,
            )
        }

    private fun <T> executeForRequest(
        operationId: UUID,
        result: () -> T,
    ): T {
        try {
            execute(operationId)
            return result()
        } catch (failure: DependencyException) {
            logger.warn("Group operation {} is saved and awaiting recovery", operationId, failure)
            throw GroupOperationPendingException(operationId, failure)
        } catch (failure: SQLException) {
            logger.warn("Group operation {} could not be finalized; recovery will retry", operationId, failure)
            throw GroupOperationPendingException(operationId, failure)
        }
    }

    private fun pending(courseId: UUID) =
        GroupOperationsTable
            .selectAll()
            .where {
                (GroupOperationsTable.courseId eq courseId) and (GroupOperationsTable.status eq "PENDING")
            }.singleOrNull()

    private fun operation(id: UUID): ResultRow =
        GroupOperationsTable
            .selectAll()
            .where { GroupOperationsTable.id eq id }
            .single()

    private fun prepare(
        actorId: UUID,
        kind: String,
        targetId: UUID,
        studentId: UUID,
    ): UUID =
        transactions.inTransaction {
            val group =
                if (kind == "REMOVE_COURSE") {
                    null
                } else {
                    repository.findGroup(targetId)
                        ?: fail("group_not_found", CourseErrorKind.NOT_FOUND)
                }
            val courseId = group?.courseId ?: targetId
            val course = repository.findCourseForUpdate(courseId) ?: fail("course_not_found", CourseErrorKind.NOT_FOUND)
            if (course.teacherAccountId != actorId) fail("course_owner_required", CourseErrorKind.FORBIDDEN)
            pending(courseId)?.let { existing ->
                if (existing[GroupOperationsTable.studentId] == studentId &&
                    existing[GroupOperationsTable.targetId] == targetId && existing[GroupOperationsTable.kind] == kind
                ) {
                    return@inTransaction existing[GroupOperationsTable.id]
                }
                fail("group_operation_in_progress", CourseErrorKind.CONFLICT)
            }
            val enrollment =
                repository.findEnrollment(courseId, studentId)?.takeIf { it.status == ParticipationStatus.ACTIVE }
                    ?: fail(
                        if (kind == "ADD") "active_enrollment_required" else "enrollment_not_found",
                        if (kind == "ADD") CourseErrorKind.BAD_REQUEST else CourseErrorKind.NOT_FOUND,
                    )
            val membership = repository.findActiveMembership(courseId, studentId)
            if (kind == "ADD" && membership != null) fail("student_already_in_group", CourseErrorKind.CONFLICT)
            if (kind == "REMOVE_GROUP" && membership?.groupId != targetId) fail("group_member_not_found", CourseErrorKind.NOT_FOUND)
            val id = UUID.randomUUID()
            GroupOperationsTable.insert {
                it[GroupOperationsTable.id] = id
                it[GroupOperationsTable.courseId] = courseId
                it[GroupOperationsTable.studentId] = studentId
                it[GroupOperationsTable.targetId] = targetId
                it[GroupOperationsTable.kind] = kind
                it[priceMinor] = enrollment.priceMinor
                it[membershipId] = if (kind == "ADD") UUID.randomUUID() else membership?.id ?: UUID.randomUUID()
                it[createdAt] = clock.instant()
            }
            id
        }

    fun execute(id: UUID) {
        val row = transactions.inTransaction { operation(id) }
        if (row[GroupOperationsTable.status] == "CONFLICT") fail("schedule_conflict", CourseErrorKind.CONFLICT)
        if (row[GroupOperationsTable.status] == "DONE") return
        transactions.inTransaction {
            GroupOperationsTable.update({ (GroupOperationsTable.id eq id) and (GroupOperationsTable.status eq "PENDING") }) {
                it[lastAttemptAt] = clock.instant()
            }
        }
        val command =
            GroupScheduleCommand
                .newBuilder()
                .setOperationId(id.toString())
                .setKind(row[GroupOperationsTable.kind])
                .setTargetId(row[GroupOperationsTable.targetId].toString())
                .setStudentId(row[GroupOperationsTable.studentId].toString())
                .setPriceMinor(row[GroupOperationsTable.priceMinor])
                .build()
        try {
            SchedulingRpcGrpc
                .newBlockingStub(clients.channel("scheduling"))
                .withDeadlineAfter(2, TimeUnit.SECONDS)
                .applyGroupChange(command)
        } catch (failure: StatusRuntimeException) {
            if (failure.status.code == Status.Code.ALREADY_EXISTS) {
                transactions.inTransaction {
                    GroupOperationsTable.update({ GroupOperationsTable.id eq id }) { it[status] = "CONFLICT" }
                }
                fail("schedule_conflict", CourseErrorKind.CONFLICT)
            }
            throw DependencyException("dependency_unavailable", failure.status.code == Status.Code.DEADLINE_EXCEEDED, failure)
        }
        transactions.inTransaction {
            repository.findCourseForUpdate(row[GroupOperationsTable.courseId]) ?: error("Missing operation course")
            val current = operation(id)
            if (current[GroupOperationsTable.status] == "DONE") return@inTransaction
            val courseId = current[GroupOperationsTable.courseId]
            val studentId = current[GroupOperationsTable.studentId]
            when (current[GroupOperationsTable.kind]) {
                "ADD" ->
                    repository.createMembership(
                        GroupMembership(
                            current[GroupOperationsTable.membershipId],
                            current[GroupOperationsTable.targetId],
                            courseId,
                            studentId,
                            ParticipationStatus.ACTIVE,
                            current[GroupOperationsTable.createdAt],
                        ),
                    )
                "REMOVE_GROUP" -> repository.deactivateMembership(current[GroupOperationsTable.membershipId], clock.instant())
                "REMOVE_COURSE" -> {
                    repository.deactivateMemberships(courseId, studentId, clock.instant())
                    repository.deactivateEnrollment(courseId, studentId, clock.instant())
                }
            }
            GroupOperationsTable.update({ GroupOperationsTable.id eq id }) { it[status] = "DONE" }
        }
    }

    override fun close() {
        worker?.close()
    }

    private fun fail(
        code: String,
        kind: CourseErrorKind,
    ): Nothing = throw CourseException(code, kind)
}
