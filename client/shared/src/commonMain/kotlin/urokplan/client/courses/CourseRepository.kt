package urokplan.client.courses

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import urokplan.client.network.Api

class CourseRepository(private val api: Api) {
    suspend fun list(): List<Course> = api.read("/api/courses")
    suspend fun get(id: String): Course = api.read("/api/courses/$id")
    suspend fun enrollments(id: String): List<Enrollment> = api.read("/api/courses/$id/enrollments")
    suspend fun create(title: String, subject: String): Course = api.change(HttpMethod.Post, "/api/courses", buildJsonObject {
        put("title", title); put("subject", subject); put("format", "INDIVIDUAL")
    })
    suspend fun enroll(course: String, student: String, price: Long) {
        api.send(HttpMethod.Post, "/api/courses/$course/enrollments", buildJsonObject {
            put("studentPublicId", student); put("priceMinor", price)
        })
    }
}
