package urokplan.client.assignments

data class DraftState(
    val text: String = "",
    val links: String = "",
    val version: Int = 0,
    val dirty: Boolean = false,
    val saving: Boolean = false,
    val paused: Boolean = false,
    val message: String = "Изменения сохраняются после двухсекундной паузы",
)
