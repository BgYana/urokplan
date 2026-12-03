package urokplan.scheduling

import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import urokplan.scheduling.application.ScheduleDetails
import urokplan.scheduling.application.ScheduleDetailsLoader
import urokplan.scheduling.application.ScheduleReferenceReader
import java.util.UUID
import kotlin.system.measureNanoTime
import kotlin.test.assertEquals

class ScheduleLoadingExperiment {
    @Test
    fun `compare identical sequential and concurrent grpc reads`() =
        runBlocking {
            ScheduleRpcFixture(concurrency = 4, responseDelayMillis = 200).use { rpc ->
                val courseIds = (1L..4L).mapTo(linkedSetOf()) { UUID(1, it) }
                val accountIds = (1L..3L).mapTo(linkedSetOf()) { UUID(2, it) }
                val loader = ScheduleDetailsLoader(rpc.reader)
                val expected = ScheduleDetails(courseIds.associateWith(ScheduleRpcFixture::course), accountIds.associateWith(ScheduleRpcFixture::account))
                repeat(2) {
                    assertEquals(expected, sequential(rpc.reader, courseIds, accountIds))
                    assertEquals(expected, loader.load(courseIds, accountIds))
                }
                val sequentialTimes = mutableListOf<Long>()
                val concurrentTimes = mutableListOf<Long>()
                repeat(7) { iteration ->
                    suspend fun sequentialSample() {
                        sequentialTimes += measureNanoTime { assertEquals(expected, sequential(rpc.reader, courseIds, accountIds)) }
                    }

                    suspend fun concurrentSample() {
                        concurrentTimes += measureNanoTime { assertEquals(expected, loader.load(courseIds, accountIds)) }
                    }
                    if (iteration % 2 == 0) {
                        sequentialSample()
                        concurrentSample()
                    } else {
                        concurrentSample()
                        sequentialSample()
                    }
                }
                val sequentialMs = sequentialTimes.sorted()[3] / 1_000_000.0
                val concurrentMs = concurrentTimes.sorted()[3] / 1_000_000.0
                println("Schedule loading: real localhost gRPC, 4 distinct courses, 1 account batch, 200 ms response delay, concurrency 4")
                println("Warmup: 2 pairs; samples: 7 pairs; timed region: reference loading only; equal results verified")
                println("Sequential median: %.2f ms; concurrent median: %.2f ms; ratio: %.2fx".format(sequentialMs, concurrentMs, sequentialMs / concurrentMs))
            }
        }

    private suspend fun sequential(
        reader: ScheduleReferenceReader,
        courses: Set<UUID>,
        accounts: Set<UUID>,
    ): ScheduleDetails {
        val courseData = courses.associateWith { requireNotNull(reader.findCourse(it)) }
        return ScheduleDetails(courseData, reader.findAccountsByIds(accounts))
    }
}
