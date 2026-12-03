package urokplan.transport.servers

import io.grpc.stub.StreamObserver
import urokplan.rpc.Empty
import urokplan.rpc.GroupScheduleCommand
import urokplan.rpc.Id
import urokplan.rpc.LessonResult
import urokplan.rpc.LessonsResult
import urokplan.rpc.Pair
import urokplan.rpc.SchedulingRpcGrpc
import urokplan.scheduling.application.SchedulingApi
import urokplan.transport.mapping.uuid
import urokplan.transport.mapping.wire

fun schedulingRpc(
    api: SchedulingApi,
    applyChange: (GroupScheduleCommand) -> Unit,
) = object : SchedulingRpcGrpc.SchedulingRpcImplBase() {
    override fun findLesson(
        request: Id,
        observer: StreamObserver<LessonResult>,
    ) = reply(observer) {
        LessonResult.newBuilder().apply { api.findLesson(request.value.uuid())?.let { setLesson(it.wire()) } }.build()
    }

    override fun participantLessons(
        request: Pair,
        observer: StreamObserver<LessonsResult>,
    ) = reply(observer) {
        LessonsResult.newBuilder().addAllLessons(api.listParticipantLessons(request.first.uuid(), request.second.uuid()).map { it.wire() }).build()
    }

    override fun applyGroupChange(
        request: GroupScheduleCommand,
        observer: StreamObserver<Empty>,
    ) = reply(observer) {
        applyChange(request)
        Empty.getDefaultInstance()
    }
}
