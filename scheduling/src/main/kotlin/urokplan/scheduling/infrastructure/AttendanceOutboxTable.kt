package urokplan.scheduling.infrastructure

import org.jetbrains.exposed.sql.Table

internal object AttendanceOutboxTable : Table("scheduling.attendance_outbox") {
    val sequence = long("sequence").autoIncrement()
    val eventId = uuid("event_id")
    val key = text("event_key")
    val payload = binary("payload")
    val published = bool("published").default(false)
    override val primaryKey = PrimaryKey(sequence)
}
