package urokplan.scheduling.infrastructure

import org.jetbrains.exposed.sql.insert
import urokplan.rpc.AttendanceEvent
import urokplan.scheduling.application.AttendanceBillingUpdater
import urokplan.scheduling.application.LessonReference
import urokplan.scheduling.application.ParticipantReference
import urokplan.transport.mapping.wire
import java.time.Clock
import java.util.UUID

class AttendanceOutbox(
    private val clock: Clock,
) : AttendanceBillingUpdater {
    override fun attendanceChanged(
        lesson: LessonReference,
        participant: ParticipantReference,
    ) {
        val eventId = UUID.randomUUID()
        val event =
            AttendanceEvent
                .newBuilder()
                .setEventId(eventId.toString())
                .setSchemaVersion(1)
                .setOccurredAt(clock.instant().wire())
                .setLesson(lesson.wire())
                .setParticipant(participant.wire())
                .setActorId(lesson.teacherId.toString())
                .build()
        AttendanceOutboxTable.insert {
            it[AttendanceOutboxTable.eventId] = eventId
            it[key] = "${lesson.courseId}:${participant.studentId}"
            it[payload] = event.toByteArray()
        }
    }
}
