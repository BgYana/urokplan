package urokplan.client.payments

import kotlinx.serialization.Serializable

@Serializable
data class PaymentSummary(val availableUnits: Int, val charges: List<Charge>, val payments: List<Payment>, val futureCoveredLessonIds: List<String>)
