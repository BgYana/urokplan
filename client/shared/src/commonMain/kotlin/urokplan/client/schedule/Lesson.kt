package urokplan.client.schedule

import kotlinx.serialization.Serializable

@Serializable
data class Lesson(
    val id: String,
    val courseId: String,
    val courseTitle: String,
    val startsAt: String,
    val endsAt: String,
    val status: String,
    val participants: List<LessonParticipant>,
    val callLink: String? = null,
)
