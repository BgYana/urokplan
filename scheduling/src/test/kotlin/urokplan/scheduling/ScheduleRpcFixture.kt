package urokplan.scheduling

import io.grpc.Context
import io.grpc.Server
import io.grpc.Status
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import io.grpc.stub.ServerCallStreamObserver
import io.grpc.stub.StreamObserver
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import urokplan.courses.application.CourseReference
import urokplan.courses.domain.CourseFormat
import urokplan.identity.application.AccountReference
import urokplan.identity.domain.AccountRole
import urokplan.rpc.AccountsResult
import urokplan.rpc.CourseResult
import urokplan.rpc.CoursesRpcGrpc
import urokplan.rpc.Id
import urokplan.rpc.IdentityRpcGrpc
import urokplan.rpc.Ids
import urokplan.transport.RpcClients
import urokplan.transport.clients.RpcScheduleReferenceReader
import urokplan.transport.mapping.wire
import java.util.UUID
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

internal class ScheduleRpcFixture(
    concurrency: Int = 4,
    rpcTimeoutMillis: Long = 2_000,
    private val responseDelayMillis: Long? = null,
) : AutoCloseable {
    val courseCalls = Channel<CourseCall>(Channel.UNLIMITED)
    val accountCalls = Channel<AccountCall>(Channel.UNLIMITED)
    val maxActiveCourses = AtomicInteger()
    private val activeCourses = AtomicInteger()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val server: Server =
        NettyServerBuilder
            .forPort(0)
            .addService(
                object : CoursesRpcGrpc.CoursesRpcImplBase() {
                    override fun findCourse(
                        request: Id,
                        responseObserver: StreamObserver<CourseResult>,
                    ) {
                        val observer = responseObserver as ServerCallStreamObserver<CourseResult>
                        maxActiveCourses.accumulateAndGet(activeCourses.incrementAndGet(), ::maxOf)
                        val call =
                            CourseCall(
                                UUID.fromString(request.value),
                                observer,
                                System.nanoTime() + Context.current().deadline.timeRemaining(TimeUnit.NANOSECONDS),
                            ) { activeCourses.decrementAndGet() }
                        observer.setOnCancelHandler {
                            call.finish()
                            observer.onError(Status.CANCELLED.asRuntimeException())
                            call.cancelled.complete(Unit)
                        }
                        courseCalls.trySend(call).getOrThrow()
                        responseDelayMillis?.let { delayMillis ->
                            val job =
                                scope.launch {
                                    delay(delayMillis)
                                    call.succeed()
                                }
                            call.cancelled.invokeOnCompletion { job.cancel() }
                        }
                    }
                },
            ).addService(
                object : IdentityRpcGrpc.IdentityRpcImplBase() {
                    override fun findAccounts(
                        request: Ids,
                        responseObserver: StreamObserver<AccountsResult>,
                    ) {
                        val observer = responseObserver as ServerCallStreamObserver<AccountsResult>
                        val call = AccountCall(request.valuesList.map(UUID::fromString).toSet(), observer)
                        observer.setOnCancelHandler {
                            observer.onError(Status.CANCELLED.asRuntimeException())
                            call.cancelled.complete(Unit)
                        }
                        accountCalls.trySend(call).getOrThrow()
                        responseDelayMillis?.let { delayMillis ->
                            val job =
                                scope.launch {
                                    delay(delayMillis)
                                    call.succeed()
                                }
                            call.cancelled.invokeOnCompletion { job.cancel() }
                        }
                    }
                },
            ).build()
            .start()
    val clients = RpcClients(mapOf("courses" to "localhost:${server.port}", "identity" to "localhost:${server.port}"))
    val reader = RpcScheduleReferenceReader(clients, concurrency, rpcTimeoutMillis)

    override fun close() {
        scope.cancel()
        server.shutdownNow().awaitTermination(5, TimeUnit.SECONDS)
        clients.close()
    }

    class CourseCall(
        val id: UUID,
        private val observer: ServerCallStreamObserver<CourseResult>,
        val deadlineNanos: Long,
        private val onFinished: () -> Unit,
    ) {
        val cancelled = CompletableDeferred<Unit>()
        private val finished = AtomicBoolean()

        fun finish() {
            if (finished.compareAndSet(false, true)) onFinished()
        }

        fun succeed() {
            finish()
            observer.onNext(CourseResult.newBuilder().setCourse(course(id).wire()).build())
            observer.onCompleted()
        }

        fun fail(status: Status) {
            finish()
            observer.onError(status.asRuntimeException())
        }
    }

    class AccountCall(
        val ids: Set<UUID>,
        private val observer: ServerCallStreamObserver<AccountsResult>,
    ) {
        val cancelled = CompletableDeferred<Unit>()

        fun succeed() {
            observer.onNext(AccountsResult.newBuilder().addAllAccounts(ids.map { account(it).wire() }).build())
            observer.onCompleted()
        }

        fun fail(status: Status) = observer.onError(status.asRuntimeException())
    }

    companion object {
        val teacherId: UUID = UUID.fromString("00000000-0000-0000-0000-000000000001")

        fun course(id: UUID) = CourseReference(id, teacherId, CourseFormat.GROUP, "Course $id", null)

        fun account(id: UUID) = AccountReference(id, "public-$id", "Student $id", setOf(AccountRole.STUDENT))
    }
}
