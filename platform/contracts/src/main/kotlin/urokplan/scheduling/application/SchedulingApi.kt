package urokplan.scheduling.application

import java.util.UUID

interface SchedulingApi {
    fun findLesson(id: UUID): LessonReference?

    fun listParticipantLessons(
        courseId: UUID,
        studentId: UUID,
    ): List<LessonReference>
}
