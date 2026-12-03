package urokplan.transport.mapping

import urokplan.rpc.LessonMessage
import urokplan.scheduling.application.LessonReference
import urokplan.scheduling.domain.LessonStatus

fun LessonReference.wire(): LessonMessage =
    LessonMessage
        .newBuilder()
        .setId(id.toString())
        .setCourseId(courseId.toString())
        .setTeacherId(teacherId.toString())
        .setStartsAt(startsAt.wire())
        .setEndsAt(endsAt.wire())
        .setStatus(status.name)
        .addAllParticipants(participants.map { it.wire() })
        .build()

fun LessonMessage.model(): LessonReference =
    LessonReference(
        id.uuid(),
        courseId.uuid(),
        teacherId.uuid(),
        startsAt.instant(),
        endsAt.instant(),
        LessonStatus.valueOf(status),
        participantsList.map { it.model() },
    )
