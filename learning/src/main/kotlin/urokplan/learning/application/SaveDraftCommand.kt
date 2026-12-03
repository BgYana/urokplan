package urokplan.learning.application

data class SaveDraftCommand(
    val text: String?,
    val links: List<String>,
)
