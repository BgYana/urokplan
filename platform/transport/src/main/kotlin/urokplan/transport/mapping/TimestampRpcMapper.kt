package urokplan.transport.mapping

import com.google.protobuf.Timestamp
import java.time.Instant

fun Instant.wire(): Timestamp =
    Timestamp
        .newBuilder()
        .setSeconds(epochSecond)
        .setNanos(nano)
        .build()

fun Timestamp.instant(): Instant = Instant.ofEpochSecond(seconds, nanos.toLong())
