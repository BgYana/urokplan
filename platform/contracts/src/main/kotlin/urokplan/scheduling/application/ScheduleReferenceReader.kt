package urokplan.scheduling.application

import urokplan.courses.application.CourseReference
import urokplan.identity.application.AccountReference
import java.util.UUID

interface ScheduleReferenceReader {
    suspend fun findCourse(id: UUID): CourseReference?

    suspend fun findAccountsByIds(ids: Set<UUID>): Map<UUID, AccountReference>
}
