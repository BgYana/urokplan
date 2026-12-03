package urokplan.transport

import io.grpc.BindableService
import io.grpc.Server
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import io.ktor.http.HttpStatusCode
import io.ktor.serialization.kotlinx.json.json
import io.ktor.server.application.install
import io.ktor.server.engine.embeddedServer
import io.ktor.server.netty.Netty
import io.ktor.server.plugins.contentnegotiation.ContentNegotiation
import io.ktor.server.plugins.statuspages.StatusPages
import io.ktor.server.response.respond
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.routing
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import org.slf4j.LoggerFactory
import urokplan.database.DatabaseConfig
import urokplan.database.DatabaseFactory
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class ServiceRuntime(
    val name: String,
    config: DatabaseConfig =
        DatabaseConfig(
            jdbcUrl = System.getenv("DB_URL") ?: "jdbc:postgresql://localhost:5432/${name}_db",
            username = System.getenv("DB_USER") ?: name,
            password = System.getenv("DB_PASSWORD") ?: error("DB_PASSWORD is required"),
            maximumPoolSize = (System.getenv("DB_POOL_SIZE") ?: "5").toInt(),
        ),
    private val httpPort: Int = (System.getenv("PORT") ?: "8080").toInt(),
    private val grpcPort: Int = (System.getenv("GRPC_PORT") ?: "9090").toInt(),
    val clients: RpcClients = RpcClients(),
) : AutoCloseable {
    val database = DatabaseFactory.start(config, "db/changelog/$name-master.yaml")
    private val resources = mutableListOf<AutoCloseable>()
    private val closed = AtomicBoolean()
    private val stopped = CountDownLatch(1)
    private val executor = Executors.newFixedThreadPool(8)
    private var grpc: Server? = null
    private var http: AutoCloseable? = null
    private var readiness: () -> Boolean = { true }

    fun <T : AutoCloseable> manage(resource: T): T = resource.also { resources.add(it) }

    fun readyWhen(check: () -> Boolean) {
        readiness = check
    }

    fun awaitShutdown() = stopped.await()

    fun start(
        services: List<BindableService> = emptyList(),
        routes: Route.() -> Unit,
    ) {
        if (services.isNotEmpty()) {
            grpc =
                NettyServerBuilder
                    .forPort(grpcPort)
                    .executor(executor)
                    .apply { services.forEach(::addService) }
                    .build()
                    .start()
        }
        val engine =
            embeddedServer(Netty, port = httpPort, host = "0.0.0.0") {
                install(ContentNegotiation) { json() }
                install(StatusPages) {
                    exception<DependencyException> { call, failure ->
                        call.respond(
                            if (failure.timedOut) HttpStatusCode.GatewayTimeout else HttpStatusCode.ServiceUnavailable,
                            TransportError(if (failure.timedOut) "dependency_timeout" else failure.code),
                        )
                    }
                    exception<Exception> { call, failure ->
                        if (failure is CancellationException) throw failure
                        LoggerFactory.getLogger(name).error("Unhandled REST failure", failure)
                        call.respond(HttpStatusCode.InternalServerError, TransportError("internal_server_error"))
                    }
                }
                routing {
                    get("/api/health") {
                        val databaseReady = database.isReady()
                        val ready = databaseReady && readiness() && !closed.get()
                        call.respond(
                            if (ready) HttpStatusCode.OK else HttpStatusCode.ServiceUnavailable,
                            mapOf("status" to if (ready) "UP" else "DOWN", "database" to if (databaseReady) "UP" else "DOWN", "service" to name),
                        )
                    }
                    routes()
                }
            }.start(wait = false)
        http = AutoCloseable { engine.stop(1_000, 5_000) }
        Runtime.getRuntime().addShutdownHook(Thread({ close() }, "$name-shutdown"))
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        http?.close()
        grpc?.let { server ->
            server.shutdown()
            if (!server.awaitTermination(5, TimeUnit.SECONDS)) server.shutdownNow()
        }
        resources.asReversed().forEach {
            runCatching { it.close() }.onFailure { e -> LoggerFactory.getLogger(name).error("Shutdown failure", e) }
        }
        clients.close()
        executor.shutdownNow()
        executor.awaitTermination(5, TimeUnit.SECONDS)
        database.close()
        stopped.countDown()
    }
}
