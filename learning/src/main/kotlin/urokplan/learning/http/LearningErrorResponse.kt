package urokplan.learning.http

import kotlinx.serialization.Serializable

@Serializable
data class LearningErrorResponse(
    val code: String,
)
