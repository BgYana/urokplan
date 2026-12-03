package urokplan.courses

import urokplan.courses.application.GroupScheduleUpdater
import urokplan.courses.http.courseRoutes
import urokplan.courses.http.groupOperationRoutes
import urokplan.courses.infrastructure.RecoverableGroupOperations
import urokplan.transport.ServiceRuntime
import urokplan.transport.servers.coursesRpc
import java.time.Clock
import java.util.UUID

fun main() {
    val runtime = ServiceRuntime("courses")
    try {
        val remoteOnly =
            object : GroupScheduleUpdater {
                override fun addStudentToFutureLessons(
                    groupId: UUID,
                    studentId: UUID,
                    priceMinor: Long,
                ): Unit = error("Use recoverable operation")

                override fun removeStudentFromFutureLessons(
                    groupId: UUID,
                    studentId: UUID,
                ): Unit = error("Use recoverable operation")

                override fun removeStudentFromCourseFutureGroupLessons(
                    courseId: UUID,
                    studentId: UUID,
                ): Unit = error("Use recoverable operation")
            }
        val clock = Clock.systemUTC()
        val module = CoursesModule.create(runtime.database, runtime.clients.identity, runtime.clients.relationships, clock, remoteOnly, recoverableGroups = true)
        val useCases = runtime.manage(RecoverableGroupOperations(module.useCases, runtime.database, runtime.clients.identity, runtime.clients, clock))
        runtime.start(listOf(coursesRpc(module.api))) {
            courseRoutes(useCases, runtime.clients.authentication)
            groupOperationRoutes(useCases, runtime.clients.authentication)
        }
        runtime.awaitShutdown()
    } catch (failure: Exception) {
        runtime.close()
        throw failure
    }
}
