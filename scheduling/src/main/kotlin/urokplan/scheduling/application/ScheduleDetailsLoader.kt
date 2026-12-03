package urokplan.scheduling.application

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import urokplan.transport.DependencyException
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

class ScheduleDetailsLoader(
    private val references: ScheduleReferenceReader,
    private val timeoutMillis: Long = 5_000,
) {
    init {
        require(timeoutMillis > 0)
    }

    suspend fun load(
        courseIds: Set<UUID>,
        accountIds: Set<UUID>,
    ): ScheduleDetails =
        withTimeoutOrNull(timeoutMillis.milliseconds) {
            coroutineScope {
                val courses =
                    courseIds.associateWith { id ->
                        async { references.findCourse(id) ?: error("Lesson references a missing course") }
                    }
                val accounts = async { if (accountIds.isEmpty()) emptyMap() else references.findAccountsByIds(accountIds) }
                ScheduleDetails(courses.mapValues { it.value.await() }, accounts.await())
            }
        } ?: throw DependencyException("dependency_timeout", timedOut = true)
}
