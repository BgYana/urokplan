package urokplan.transport.clients

import com.google.common.util.concurrent.ForwardingListenableFuture.SimpleForwardingListenableFuture
import com.google.common.util.concurrent.ListenableFuture
import io.grpc.Status
import io.grpc.StatusRuntimeException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import urokplan.courses.application.CourseReference
import urokplan.identity.application.AccountReference
import urokplan.rpc.CoursesRpcGrpc
import urokplan.rpc.Id
import urokplan.rpc.IdentityRpcGrpc
import urokplan.rpc.Ids
import urokplan.scheduling.application.ScheduleReferenceReader
import urokplan.transport.DependencyException
import urokplan.transport.RpcClients
import urokplan.transport.mapping.model
import java.util.UUID
import java.util.concurrent.TimeUnit

class RpcScheduleReferenceReader(
    private val clients: RpcClients,
    courseConcurrency: Int = 4,
    private val rpcTimeoutMillis: Long = 2_000,
) : ScheduleReferenceReader {
    private val courses = Semaphore(courseConcurrency)

    init {
        require(rpcTimeoutMillis > 0)
    }

    override suspend fun findCourse(id: UUID): CourseReference? =
        courses.withPermit {
            read { remaining ->
                val result =
                    CoursesRpcGrpc
                        .newFutureStub(clients.channel("courses"))
                        .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                        .findCourse(Id.newBuilder().setValue(id.toString()).build())
                        .awaitRpc()
                if (result.hasCourse()) result.course.model() else null
            }
        }

    override suspend fun findAccountsByIds(ids: Set<UUID>): Map<UUID, AccountReference> {
        if (ids.isEmpty()) return emptyMap()
        return read { remaining ->
            IdentityRpcGrpc
                .newFutureStub(clients.channel("identity"))
                .withDeadlineAfter(remaining, TimeUnit.NANOSECONDS)
                .findAccounts(Ids.newBuilder().addAllValues(ids.map(UUID::toString)).build())
                .awaitRpc()
                .accountsList
                .map { it.model() }
                .associateBy { it.id }
        }
    }

    private suspend fun <T> read(block: suspend (Long) -> T): T {
        val until = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(rpcTimeoutMillis)
        repeat(2) { attempt ->
            currentCoroutineContext().ensureActive()
            try {
                return block((until - System.nanoTime()).coerceAtLeast(1))
            } catch (failure: StatusRuntimeException) {
                if (failure.status.code != Status.Code.UNAVAILABLE || attempt == 1 || System.nanoTime() >= until) {
                    throw DependencyException("dependency_unavailable", failure.status.code == Status.Code.DEADLINE_EXCEEDED, failure)
                }
            }
        }
        error("unreachable")
    }

    private suspend fun <T> ListenableFuture<T>.awaitRpc(): T =
        object : SimpleForwardingListenableFuture<T>(this) {
            override fun cancel(mayInterruptIfRunning: Boolean): Boolean = super.cancel(true)
        }.await()
}
