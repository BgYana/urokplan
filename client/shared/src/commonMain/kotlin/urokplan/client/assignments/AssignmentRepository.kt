package urokplan.client.assignments

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import urokplan.client.network.Api

class AssignmentRepository(private val api: Api) {
    suspend fun list(lessonId: String? = null): List<Assignment> =
        api.read(if (lessonId == null) "/api/assignments" else "/api/assignments?lessonId=$lessonId")
    suspend fun get(id: String): Assignment = api.read("/api/assignments/$id")
    suspend fun create(lesson: String, students: List<String>, text: String, links: List<String>, deadline: String?): Assignment =
        api.change(HttpMethod.Post, "/api/assignments", buildJsonObject {
            put("lessonId", lesson); put("text", text)
            putJsonArray("links") { links.forEach { add(it) } }
            putJsonArray("targetStudentPublicIds") { students.forEach { add(it) } }
            if (deadline != null) put("deadline", deadline)
        })
    suspend fun save(id: String, text: String, links: List<String>): Submission =
        api.change(HttpMethod.Put, "/api/assignments/$id/submissions/draft", buildJsonObject {
            put("text", text); putJsonArray("links") { links.forEach { add(it) } }
        })
    suspend fun submit(id: String): Submission = api.change(HttpMethod.Post, "/api/assignments/$id/submissions")
    suspend fun review(id: String, decision: String, score: Int, comment: String) {
        api.send(HttpMethod.Put, "/api/submissions/$id/review", buildJsonObject {
            put("decision", decision); put("score", score); put("comment", comment)
        })
    }
}
