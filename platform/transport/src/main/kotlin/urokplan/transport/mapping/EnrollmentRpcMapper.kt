package urokplan.transport.mapping

import urokplan.courses.application.EnrollmentReference
import urokplan.rpc.EnrollmentMessage

fun EnrollmentReference.wire(): EnrollmentMessage =
    EnrollmentMessage
        .newBuilder()
        .setCourseId(courseId.toString())
        .setStudentId(studentId.toString())
        .setPriceMinor(priceMinor)
        .build()

fun EnrollmentMessage.model(): EnrollmentReference = EnrollmentReference(courseId.uuid(), studentId.uuid(), priceMinor)
