package urokplan.learning.application

data class FeedbackCommand(
    val mood: Int,
    val difficulty: Int,
    val comment: String?,
)
