package urokplan.scheduling.infrastructure

import org.apache.kafka.clients.producer.KafkaProducer
import org.apache.kafka.clients.producer.ProducerRecord
import org.jetbrains.exposed.sql.SqlExpressionBuilder.eq
import org.jetbrains.exposed.sql.selectAll
import org.jetbrains.exposed.sql.update
import urokplan.database.TransactionRunner
import urokplan.transport.KafkaSettings
import urokplan.transport.PollingWorker
import java.time.Duration
import java.util.concurrent.TimeUnit

class AttendancePublisher(
    private val transactions: TransactionRunner,
    bootstrap: String = KafkaSettings.bootstrap,
    startAutomatically: Boolean = true,
) : AutoCloseable {
    private val producer = KafkaProducer<String, ByteArray>(KafkaSettings.producer(bootstrap))
    private val worker = if (startAutomatically) PollingWorker("attendance-outbox") { publishBatch() } else null

    fun publishBatch() {
        val rows =
            transactions.inTransaction {
                AttendanceOutboxTable
                    .selectAll()
                    .where { AttendanceOutboxTable.published eq false }
                    .orderBy(AttendanceOutboxTable.sequence)
                    .limit(50)
                    .toList()
            }
        rows.forEach { row ->
            producer
                .send(ProducerRecord(KafkaSettings.ATTENDANCE_TOPIC, row[AttendanceOutboxTable.key], row[AttendanceOutboxTable.payload]))
                .get(8, TimeUnit.SECONDS)
            transactions.inTransaction {
                AttendanceOutboxTable.update({ AttendanceOutboxTable.sequence eq row[AttendanceOutboxTable.sequence] }) {
                    it[published] = true
                }
            }
        }
    }

    override fun close() {
        worker?.close()
        producer.close(Duration.ofSeconds(3))
    }
}
