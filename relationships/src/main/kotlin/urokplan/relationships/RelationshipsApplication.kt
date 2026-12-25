package urokplan.relationships

import urokplan.relationships.http.relationshipRoutes
import urokplan.transport.ServiceRuntime
import urokplan.transport.servers.relationshipsRpc
import java.time.Clock

fun main() {
    val runtime = ServiceRuntime("relationships")
    try {
        val module = RelationshipsModule.create(runtime.database, runtime.clients.identity, Clock.systemUTC())
        runtime.start(listOf(relationshipsRpc(module.api))) {
            relationshipRoutes(module.useCases, runtime.clients.authentication)
        }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
