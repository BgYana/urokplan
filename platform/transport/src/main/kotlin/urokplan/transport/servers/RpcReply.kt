package urokplan.transport.servers

import io.grpc.Status
import io.grpc.stub.StreamObserver
import org.slf4j.LoggerFactory
import urokplan.courses.application.GroupScheduleConflictException
import urokplan.transport.DependencyException

internal fun <T> reply(
    observer: StreamObserver<T>,
    block: () -> T,
) {
    try {
        observer.onNext(block())
        observer.onCompleted()
    } catch (failure: Exception) {
        val status =
            when (failure) {
                is GroupScheduleConflictException -> Status.ALREADY_EXISTS.withDescription("schedule_conflict")
                is IllegalArgumentException -> Status.INVALID_ARGUMENT.withDescription("invalid_request")
                is DependencyException -> if (failure.timedOut) Status.DEADLINE_EXCEEDED else Status.UNAVAILABLE
                else -> {
                    LoggerFactory.getLogger("RpcServer").error("RPC failed", failure)
                    Status.INTERNAL.withDescription("internal_server_error")
                }
            }
        observer.onError(status.asRuntimeException())
    }
}
