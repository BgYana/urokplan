package urokplan.transport.mapping

import urokplan.rpc.ParticipantMessage
import urokplan.scheduling.application.ParticipantReference
import urokplan.scheduling.domain.AttendanceStatus

fun ParticipantReference.wire(): ParticipantMessage =
    ParticipantMessage
        .newBuilder()
        .setStudentId(studentId.toString())
        .setPriceMinor(priceMinor)
        .setAttendance(attendance.name)
        .setAttendanceVersion(attendanceVersion)
        .build()

fun ParticipantMessage.model(): ParticipantReference =
    ParticipantReference(
        studentId.uuid(),
        priceMinor,
        AttendanceStatus.valueOf(attendance),
        attendanceVersion,
    )
