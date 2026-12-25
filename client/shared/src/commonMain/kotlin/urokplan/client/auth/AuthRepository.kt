package urokplan.client.auth

import io.ktor.http.HttpMethod
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.add
import urokplan.client.network.Api

class AuthRepository(private val api: Api) {
    suspend fun login(login: String, password: String): LoginResult = api.change(HttpMethod.Post, "/api/auth/login", buildJsonObject {
        put("login", login); put("password", password)
    })
    suspend fun register(name: String, login: String, password: String, role: String) {
        api.send(HttpMethod.Post, "/api/auth/register", buildJsonObject {
            put("displayName", name); put("login", login); put("password", password)
            putJsonArray("roles") { add(role) }
        })
    }
    suspend fun logout() { api.send(HttpMethod.Post, "/api/auth/logout") }
    suspend fun profile(): Account = api.read("/api/me")
    suspend fun health() { api.read<kotlinx.serialization.json.JsonObject>("/health") }
}
