package urokplan.client.payments

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import urokplan.client.network.Api

class PaymentRepository(private val api: Api) {
    suspend fun summary(course: String, student: String): PaymentSummary = api.read("/api/courses/$course/students/$student/payment-summary")
    suspend fun preview(course: String, student: String, units: Int): PaymentPreview =
        api.change(HttpMethod.Post, "/api/courses/$course/students/$student/payment-preview", buildJsonObject { put("units", units) })
    suspend fun create(course: String, student: String, units: Int): Payment =
        api.change(HttpMethod.Post, "/api/payments", buildJsonObject {
            put("courseId", course); put("studentPublicId", student); put("units", units)
        })
    suspend fun get(id: String): Payment = api.read("/api/payments/$id")
}
