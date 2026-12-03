package urokplan.scheduling.application

interface AttendanceBillingUpdater {
    fun attendanceChanged(
        lesson: LessonReference,
        participant: ParticipantReference,
    )
}
