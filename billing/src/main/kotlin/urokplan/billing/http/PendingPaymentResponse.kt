package urokplan.billing.http

import kotlinx.serialization.Serializable

@Serializable
data class PendingPaymentResponse(
    val paymentId: String,
    val providerPaymentId: String,
    val amountMinor: Long,
    val units: Int,
    val createdAt: String,
)
