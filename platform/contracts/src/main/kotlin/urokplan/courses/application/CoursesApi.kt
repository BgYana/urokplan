package urokplan.courses.application

import java.util.UUID

interface CoursesApi {
    fun findCourse(id: UUID): CourseReference?

    fun findActiveEnrollment(
        courseId: UUID,
        studentId: UUID,
    ): EnrollmentReference?

    fun findEnrollment(
        courseId: UUID,
        studentId: UUID,
    ): EnrollmentReference?

    fun findActiveEnrollments(courseId: UUID): List<EnrollmentReference>

    fun findGroup(id: UUID): GroupReference?
}
