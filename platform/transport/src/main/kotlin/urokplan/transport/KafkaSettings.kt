package urokplan.transport

object KafkaSettings {
    const val ATTENDANCE_TOPIC = "scheduling.attendance-changed.v1"
    val bootstrap: String get() = System.getenv("KAFKA_BOOTSTRAP_SERVERS") ?: "localhost:9092"

    fun producer(bootstrap: String = this.bootstrap): Map<String, Any> =
        mapOf(
            "bootstrap.servers" to bootstrap,
            "key.serializer" to "org.apache.kafka.common.serialization.StringSerializer",
            "value.serializer" to "org.apache.kafka.common.serialization.ByteArraySerializer",
            "acks" to "all",
            "enable.idempotence" to true,
            "max.block.ms" to 3000,
            "request.timeout.ms" to 3000,
            "delivery.timeout.ms" to 6000,
        )
}
