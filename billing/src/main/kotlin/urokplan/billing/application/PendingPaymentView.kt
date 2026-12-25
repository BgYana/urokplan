package urokplan.billing.application

import java.time.Instant
import java.util.UUID

data class PendingPaymentView(
    val paymentId: UUID,
    val providerPaymentId: String,
    val amountMinor: Long,
    val units: Int,
    val createdAt: Instant,
)
