package urokplan.transport.http

import kotlinx.serialization.Serializable

@Serializable
data class ErrorResponse(
    val code: String,
)
