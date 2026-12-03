package urokplan.scheduling.application

import urokplan.courses.application.CourseReference
import urokplan.identity.application.AccountReference
import java.util.UUID

data class ScheduleDetails(
    val courses: Map<UUID, CourseReference>,
    val accounts: Map<UUID, AccountReference>,
)
