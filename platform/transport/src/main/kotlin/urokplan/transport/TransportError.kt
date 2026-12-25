package urokplan.transport

import kotlinx.serialization.Serializable

@Serializable
data class TransportError(
    val code: String,
)
