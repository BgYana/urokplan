package urokplan.client.network

import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.okhttp.OkHttp
import okhttp3.ConnectionPool
import java.util.concurrent.TimeUnit

actual fun httpEngine(): HttpClientEngine = OkHttp.create {
    config {
        retryOnConnectionFailure(false)
        connectionPool(ConnectionPool(5, 10, TimeUnit.SECONDS))
    }
}
