package urokplan.transport.clients

import io.grpc.Status
import io.grpc.StatusRuntimeException
import urokplan.transport.DependencyException
import java.util.concurrent.TimeUnit

internal fun <T> readRpc(block: (Long) -> T): T {
    val until = System.nanoTime() + TimeUnit.SECONDS.toNanos(2)
    repeat(2) { attempt ->
        try {
            return block((until - System.nanoTime()).coerceAtLeast(1))
        } catch (failure: StatusRuntimeException) {
            if (failure.status.code != Status.Code.UNAVAILABLE || attempt == 1 || System.nanoTime() >= until) {
                throw DependencyException(
                    "dependency_unavailable",
                    failure.status.code == Status.Code.DEADLINE_EXCEEDED,
                    failure,
                )
            }
        }
    }
    error("unreachable")
}
