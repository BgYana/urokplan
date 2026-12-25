package urokplan.client.payments

import kotlinx.serialization.Serializable

@Serializable
data class Payment(val id: String, val units: Int, val amountMinor: Long, val status: String, val failureCode: String? = null)
