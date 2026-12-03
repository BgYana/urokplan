package urokplan.billing.infrastructure

import org.jetbrains.exposed.sql.Table

internal object AttendanceVersionsTable : Table("billing.attendance_versions") {
    val lessonId = uuid("lesson_id")
    val studentId = uuid("student_id")
    val version = long("version")
    override val primaryKey = PrimaryKey(lessonId, studentId)
}
