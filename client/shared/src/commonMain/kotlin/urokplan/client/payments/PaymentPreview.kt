package urokplan.client.payments

import kotlinx.serialization.Serializable

@Serializable
data class PaymentPreview(val unitsToBuy: Int, val unitPriceMinor: Long, val amountMinor: Long, val debtLessonIds: List<String>, val futureLessonIds: List<String>, val remainingUnits: Int)
