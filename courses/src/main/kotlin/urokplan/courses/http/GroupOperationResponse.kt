package urokplan.courses.http

import kotlinx.serialization.Serializable

@Serializable
data class GroupOperationResponse(
    val operationId: String,
    val courseId: String,
    val kind: String,
    val status: String,
    val createdAt: String,
    val lastAttemptAt: String?,
    val membershipId: String?,
    val errorCode: String?,
)
