package urokplan.courses.infrastructure

import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.Table
import org.jetbrains.exposed.sql.and
import org.jetbrains.exposed.sql.javatime.timestamp
import org.jetbrains.exposed.sql.selectAll
import urokplan.courses.application.CourseErrorKind
import urokplan.courses.application.CourseException
import java.util.UUID

internal object GroupOperationsTable : Table("courses.group_operations") {
    val id = uuid("id")
    val courseId = uuid("course_id")
    val studentId = uuid("student_id")
    val targetId = uuid("target_id")
    val kind = varchar("kind", 32)
    val priceMinor = long("price_minor")
    val membershipId = uuid("membership_id")
    val createdAt = timestamp("created_at")
    val lastAttemptAt = timestamp("last_attempt_at").nullable()
    val status = varchar("status", 32).default("PENDING")
    override val primaryKey = PrimaryKey(id)
}

internal fun ensureGroupOperationReady(courseId: UUID) {
    ExposedCourseRepository().findCourseForUpdate(courseId)
        ?: throw CourseException("course_not_found", CourseErrorKind.NOT_FOUND)
    if (GroupOperationsTable
            .selectAll()
            .where {
                (GroupOperationsTable.courseId eq courseId) and (GroupOperationsTable.status eq "PENDING")
            }.any()
    ) {
        throw CourseException("group_operation_in_progress", CourseErrorKind.CONFLICT)
    }
}
