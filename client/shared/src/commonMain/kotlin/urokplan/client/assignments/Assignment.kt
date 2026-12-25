package urokplan.client.assignments

import kotlinx.serialization.Serializable

@Serializable
data class Assignment(
    val id: String,
    val lessonId: String,
    val text: String,
    val links: List<String>,
    val deadline: String?,
    val overdue: Boolean,
    val students: List<AssignmentStudent>,
)
