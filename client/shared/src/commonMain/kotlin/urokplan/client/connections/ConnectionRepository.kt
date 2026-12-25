package urokplan.client.connections

import io.ktor.http.HttpMethod
import io.ktor.http.encodeURLPathPart
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import urokplan.client.auth.Account
import urokplan.client.network.Api

class ConnectionRepository(private val api: Api) {
    suspend fun connections(): List<Connection> = api.read("/api/learning-connections")
    suspend fun requests(): List<ConnectionRequest> = api.read("/api/learning-connections/requests")
    suspend fun find(publicId: String): Account = api.read("/api/users/by-public-id/${publicId.encodeURLPathPart()}")
    suspend fun invite(publicId: String, teacher: Boolean) {
        api.send(HttpMethod.Post, "/api/learning-connections/requests", buildJsonObject {
            put("targetPublicId", publicId); put("actingAs", if (teacher) "TEACHER" else "STUDENT")
        })
    }
    suspend fun decide(id: String, accept: Boolean) {
        api.send(HttpMethod.Post, "/api/learning-connections/requests/$id/${if (accept) "accept" else "reject"}")
    }
}
