package urokplan.learning

import urokplan.learning.http.learningRoutes
import urokplan.transport.ServiceRuntime
import java.time.Clock

fun main() {
    val runtime = ServiceRuntime("learning")
    try {
        val module =
            LearningModule.create(
                runtime.database,
                runtime.clients.identity,
                runtime.clients.relationships,
                runtime.clients.courses,
                runtime.clients.scheduling,
                Clock.systemUTC(),
            )
        runtime.start { learningRoutes(module.useCases, runtime.clients.authentication) }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
