package urokplan.transport.mapping

import urokplan.courses.application.CourseReference
import urokplan.courses.domain.CourseFormat
import urokplan.rpc.CourseMessage

fun CourseReference.wire(): CourseMessage =
    CourseMessage
        .newBuilder()
        .setId(id.toString())
        .setTeacherId(teacherId.toString())
        .setFormat(format.name)
        .setTitle(title)
        .apply { this@wire.callLink?.let(::setCallLink) }
        .build()

fun CourseMessage.model(): CourseReference =
    CourseReference(
        id.uuid(),
        teacherId.uuid(),
        CourseFormat.valueOf(format),
        title,
        if (hasCallLink()) callLink else null,
    )
