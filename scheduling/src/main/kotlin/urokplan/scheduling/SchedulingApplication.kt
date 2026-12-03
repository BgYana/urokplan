package urokplan.scheduling

import urokplan.scheduling.http.schedulingRoutes
import urokplan.scheduling.infrastructure.AttendanceOutbox
import urokplan.scheduling.infrastructure.AttendancePublisher
import urokplan.scheduling.infrastructure.GroupCommandHandler
import urokplan.transport.ServiceRuntime
import urokplan.transport.servers.schedulingRpc
import java.time.Clock

fun main() {
    val runtime = ServiceRuntime("scheduling")
    try {
        val clock = Clock.systemUTC()
        val module =
            SchedulingModule.create(
                runtime.database,
                runtime.clients.identity,
                runtime.clients.relationships,
                runtime.clients.courses,
                AttendanceOutbox(clock),
                clock,
                runtime.clients.scheduleReferences,
                loadTimeoutMillis = (System.getenv("SCHEDULE_LOAD_TIMEOUT_MS") ?: "5000").toLong(),
            )
        val commands = GroupCommandHandler(runtime.database, SchedulingModule.createGroupScheduleUpdater(runtime.database, clock))
        runtime.manage(AttendancePublisher(runtime.database))
        runtime.start(listOf(schedulingRpc(module.api, commands::apply))) {
            schedulingRoutes(module.useCases, runtime.clients.authentication)
        }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
