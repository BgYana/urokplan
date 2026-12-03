package urokplan.transport.clients

import io.grpc.Channel
import urokplan.rpc.SchedulingRpcGrpc
import urokplan.scheduling.application.SchedulingApi
import urokplan.transport.mapping.model
import java.util.UUID
import java.util.concurrent.TimeUnit

internal class SchedulingRpcClient(
    private val channel: () -> Channel,
) : SchedulingApi {
    override fun findLesson(id: UUID) =
        readRpc {
            SchedulingRpcGrpc
                .newBlockingStub(channel())
                .withDeadlineAfter(it, TimeUnit.NANOSECONDS)
                .findLesson(id(id))
                .let { r -> if (r.hasLesson()) r.lesson.model() else null }
        }

    override fun listParticipantLessons(
        courseId: UUID,
        studentId: UUID,
    ) = readRpc {
        SchedulingRpcGrpc
            .newBlockingStub(channel())
            .withDeadlineAfter(it, TimeUnit.NANOSECONDS)
            .participantLessons(pair(courseId, studentId))
            .lessonsList
            .map { r -> r.model() }
    }
}
