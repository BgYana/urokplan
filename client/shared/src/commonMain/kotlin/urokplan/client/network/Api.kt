package urokplan.client.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.bearerAuth
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

class Api(engine: HttpClientEngine = httpEngine()) {
    val json = Json { ignoreUnknownKeys = true }
    var server = ""
    var token: String? = null
    var onUnauthorized: () -> Unit = {}
    private val client = HttpClient(engine) {
        install(ContentNegotiation) { json(json) }
        install(HttpTimeout) {
            connectTimeoutMillis = 5000
            requestTimeoutMillis = 10000
            socketTimeoutMillis = 10000
        }
        followRedirects = false
    }

    suspend inline fun <reified T> read(path: String): T = decodeResponse(send(HttpMethod.Get, path), changing = false)

    suspend inline fun <reified T> change(method: HttpMethod, path: String, body: JsonObject? = null): T =
        decodeResponse(send(method, path, body), changing = true)

    @PublishedApi
    internal inline fun <reified T> decodeResponse(text: String, changing: Boolean): T =
        try {
            json.decodeFromString(text)
        } catch (_: SerializationException) {
            throw ApiFailure(
                if (changing) "Не удалось получить результат действия."
                else "Не удалось загрузить данные. Попробуйте обновить экран.",
                uncertain = changing,
            )
        }

    suspend fun send(method: HttpMethod, path: String, body: JsonObject? = null): String {
        val changing = method != HttpMethod.Get
        try {
            val response = client.request("$server$path") {
                this.method = method
                token?.let { bearerAuth(it) }
                if (body != null) {
                    contentType(ContentType.Application.Json)
                    setBody(body)
                }
            }
            val text = response.body<String>()
            if (response.status.value !in 200..299) {
                val code = runCatching { json.parseToJsonElement(text).jsonObject["code"]?.jsonPrimitive?.content }.getOrNull()
                if (response.status.value == 401 && token != null) onUnauthorized()
                throw ApiFailure(errorMessage(response.status.value, code), changing && response.status.value >= 500)
            }
            return text
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (failure: ApiFailure) {
            throw failure
        } catch (_: Exception) {
            throw ApiFailure(
                if (changing) "Не удалось получить результат действия."
                else "Не удалось подключиться. Попробуйте ещё раз.",
                uncertain = changing,
            )
        }
    }

    fun close() = client.close()
}
