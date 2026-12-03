package urokplan.courses.http

import kotlinx.serialization.Serializable

@Serializable
data class GroupOperationAcceptedResponse(
    val operationId: String,
    val statusUrl: String,
)
