package urokplan.transport.mapping

import urokplan.courses.application.GroupReference
import urokplan.rpc.GroupMessage

fun GroupReference.wire(): GroupMessage =
    GroupMessage
        .newBuilder()
        .setId(id.toString())
        .setCourseId(courseId.toString())
        .addAllStudentIds(studentIds.map { it.toString() })
        .apply { callLink?.let(::setCallLink) }
        .build()

fun GroupMessage.model(): GroupReference =
    GroupReference(
        id.uuid(),
        courseId.uuid(),
        if (hasCallLink()) callLink else null,
        studentIdsList.map { it.uuid() }.toSet(),
    )
