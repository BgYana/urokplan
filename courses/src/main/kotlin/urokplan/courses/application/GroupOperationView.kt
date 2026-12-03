package urokplan.courses.application

import java.time.Instant
import java.util.UUID

data class GroupOperationView(
    val operationId: UUID,
    val courseId: UUID,
    val kind: String,
    val status: String,
    val createdAt: Instant,
    val lastAttemptAt: Instant?,
    val membershipId: UUID?,
    val errorCode: String?,
)
