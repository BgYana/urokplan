package urokplan.billing.infrastructure

import org.apache.kafka.clients.consumer.ConsumerConfig
import org.apache.kafka.clients.consumer.KafkaConsumer
import org.apache.kafka.clients.consumer.OffsetAndMetadata
import org.apache.kafka.common.TopicPartition
import org.apache.kafka.common.errors.WakeupException
import org.jetbrains.exposed.sql.insertIgnore
import org.slf4j.LoggerFactory
import urokplan.billing.application.BillingProcessor
import urokplan.database.TransactionRunner
import urokplan.rpc.AttendanceEvent
import urokplan.transport.KafkaSettings
import urokplan.transport.mapping.model
import urokplan.transport.mapping.uuid
import java.time.Clock
import java.time.Duration
import java.util.concurrent.atomic.AtomicBoolean

class AttendanceConsumer(
    private val transactions: TransactionRunner,
    clock: Clock,
    bootstrap: String = KafkaSettings.bootstrap,
    groupId: String = "billing-attendance-v1",
) : AutoCloseable {
    private val processor = BillingProcessor(ExposedBillingRepository(), clock)
    private val running = AtomicBoolean(true)
    private val healthy = AtomicBoolean(true)
    private val consumer =
        KafkaConsumer<String, ByteArray>(
            mapOf(
                ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG to bootstrap,
                ConsumerConfig.GROUP_ID_CONFIG to groupId,
                ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG to false,
                ConsumerConfig.AUTO_OFFSET_RESET_CONFIG to "earliest",
                ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG to "org.apache.kafka.common.serialization.StringDeserializer",
                ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG to "org.apache.kafka.common.serialization.ByteArrayDeserializer",
                ConsumerConfig.MAX_POLL_RECORDS_CONFIG to 25,
                ConsumerConfig.DEFAULT_API_TIMEOUT_MS_CONFIG to 5000,
            ),
        )
    private val thread = Thread({ consume() }, "billing-attendance-consumer").apply { start() }

    fun isHealthy(): Boolean = healthy.get() && running.get()

    fun apply(event: AttendanceEvent) {
        require(event.schemaVersion == 1 && event.hasLesson() && event.hasParticipant()) { "Unsupported attendance event" }
        val lesson = event.lesson.model()
        val participant = event.participant.model()
        require(lesson.participants.single() == participant && participant.attendanceVersion > 0)
        val eventId = event.eventId.uuid()
        val actorId = event.actorId.uuid()
        transactions.inTransaction {
            val inserted = ProcessedEventsTable.insertIgnore { it[ProcessedEventsTable.eventId] = eventId }.insertedCount
            if (inserted > 0) processor.reconcileAndCover(lesson.courseId, participant.studentId, listOf(lesson), actorId)
        }
    }

    private fun consume() {
        try {
            consumer.subscribe(listOf(KafkaSettings.ATTENDANCE_TOPIC))
            while (running.get()) {
                val records = consumer.poll(Duration.ofSeconds(1))
                for (record in records) {
                    while (running.get()) {
                        try {
                            apply(AttendanceEvent.parseFrom(record.value()))
                            consumer.commitSync(mapOf(TopicPartition(record.topic(), record.partition()) to OffsetAndMetadata(record.offset() + 1)))
                            healthy.set(true)
                            break
                        } catch (failure: Exception) {
                            if (failure is WakeupException) throw failure
                            healthy.set(false)
                            LoggerFactory.getLogger(javaClass).warn("Attendance event deferred at offset ${record.offset()}", failure)
                            Thread.sleep(1000)
                        }
                    }
                }
            }
        } catch (failure: WakeupException) {
            if (running.get()) throw failure
        } catch (failure: Exception) {
            healthy.set(false)
            LoggerFactory.getLogger(javaClass).error("Consumer stopped", failure)
        } finally {
            consumer.close(Duration.ofSeconds(3))
        }
    }

    override fun close() {
        running.set(false)
        consumer.wakeup()
        thread.join(10_000)
        check(!thread.isAlive) { "Consumer did not stop" }
    }
}
