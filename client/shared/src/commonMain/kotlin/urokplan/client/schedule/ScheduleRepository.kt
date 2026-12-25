package urokplan.client.schedule

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.addJsonObject
import urokplan.client.network.Api
import urokplan.client.network.ApiFailure

class ScheduleRepository(private val api: Api) {
    suspend fun list(from: String, to: String): List<Lesson> = api.read("/api/lessons?from=$from&to=$to")
    suspend fun get(id: String): Lesson = api.read("/api/lessons/$id")
    suspend fun create(course: String, student: String, startsAt: String, duration: Int): Lesson =
        api.change(HttpMethod.Post, "/api/lessons", buildJsonObject {
            put("courseId", course); put("startsAt", startsAt); put("durationMinutes", duration)
            putJsonArray("participants") { addJsonObject { put("studentPublicId", student) } }
        })
    suspend fun reschedule(id: String, startsAt: String, duration: Int): Lesson =
        api.change<List<Lesson>>(HttpMethod.Patch, "/api/lessons/$id/schedule", buildJsonObject {
            put("startsAt", startsAt); put("durationMinutes", duration); put("scope", "THIS")
        }).singleOrNull { it.id == id }
            ?: throw ApiFailure("Не удалось показать новое время занятия. Обновите карточку, чтобы увидеть изменения.", uncertain = true)
    suspend fun cancel(id: String) {
        api.send(HttpMethod.Post, "/api/lessons/$id/cancel", buildJsonObject { put("scope", "THIS") })
    }
    suspend fun attendance(id: String, student: String, status: String) {
        api.send(HttpMethod.Put, "/api/lessons/$id/participants/$student/attendance", buildJsonObject { put("status", status) })
    }
}
