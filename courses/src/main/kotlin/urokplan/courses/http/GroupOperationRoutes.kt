package urokplan.courses.http

import io.ktor.server.application.call
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import urokplan.courses.application.GroupOperationQueries
import urokplan.identity.application.IdentityAuthentication
import urokplan.transport.http.auth.requireAuthenticated

fun Route.groupOperationRoutes(
    operations: GroupOperationQueries,
    authentication: IdentityAuthentication,
) {
    get("/api/group-operations/{operationId}") {
        val session = call.requireAuthenticated(authentication) ?: return@get
        val operationId = call.requireUuid("operationId") ?: return@get
        call.executeCourse { operations.getOperation(session.account.id, operationId).toResponse() }
    }
}
