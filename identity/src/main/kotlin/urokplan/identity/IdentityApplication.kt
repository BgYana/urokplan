package urokplan.identity

import io.ktor.server.plugins.swagger.swaggerUI
import urokplan.identity.http.identityRoutes
import urokplan.transport.ServiceRuntime
import urokplan.transport.servers.identityRpc
import java.time.Clock

fun main() {
    val runtime = ServiceRuntime("identity")
    try {
        val module = IdentityModule.create(runtime.database, Clock.systemUTC())
        runtime.start(listOf(identityRpc(module.api, module.authentication))) {
            identityRoutes(module.useCases, module.authentication)
            swaggerUI(path = "swagger", swaggerFile = "openapi/documentation.yaml")
        }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
