package urokplan.client.payments

import kotlinx.serialization.Serializable

@Serializable
data class Charge(val status: String)
