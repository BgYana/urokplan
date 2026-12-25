package urokplan.billing.infrastructure

import org.jetbrains.exposed.sql.Table

internal object ProcessedEventsTable : Table("billing.processed_events") {
    val eventId = uuid("event_id")
    override val primaryKey = PrimaryKey(eventId)
}
