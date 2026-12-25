package urokplan.client.assignments

import kotlinx.serialization.Serializable

@Serializable
data class Submission(
    val id: String,
    val attemptNumber: Int,
    val text: String?,
    val links: List<String>,
    val status: String,
    val reviewComment: String?,
    val score: Int?,
)
