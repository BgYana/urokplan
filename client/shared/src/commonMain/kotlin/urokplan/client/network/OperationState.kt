package urokplan.client.network

data class OperationState(
    val loading: Boolean = false,
    val submitting: Boolean = false,
    val error: String? = null,
    val uncertain: Boolean = false,
    val notice: String? = null,
)
