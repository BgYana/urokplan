package urokplan.scheduling

import io.grpc.Status
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import org.junit.jupiter.api.Test
import urokplan.scheduling.application.ScheduleDetailsLoader
import urokplan.transport.DependencyException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ScheduleLoadingTest {
    @Test
    fun `courses and account batch start before any response arrives`() =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture().use { rpc ->
                    val ids = List(4) { UUID.randomUUID() }.toSet()
                    val accountIds = setOf(UUID.randomUUID(), UUID.randomUUID())
                    val load = async { ScheduleDetailsLoader(rpc.reader).load(ids, accountIds) }
                    // Receiving all five calls before replying proves overlap without a speed threshold.
                    val courses = List(4) { rpc.courseCalls.receive() }
                    val accounts = rpc.accountCalls.receive()
                    assertEquals(ids, courses.map { it.id }.toSet())
                    assertEquals(accountIds, accounts.ids)
                    courses.reversed().forEach { it.succeed() }
                    accounts.succeed()
                    val result = load.await()
                    assertEquals(ids, result.courses.keys)
                    assertEquals(accountIds, result.accounts.keys)
                    assertTrue(rpc.accountCalls.tryReceive().isFailure)
                }
            }
        }

    @Test
    fun `course limit is shared across loaders and releases permits on success`() =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture(concurrency = 2).use { rpc ->
                    val firstIds = List(3) { UUID.randomUUID() }.toSet()
                    val secondIds = List(3) { UUID.randomUUID() }.toSet()
                    val first = async { ScheduleDetailsLoader(rpc.reader).load(firstIds, emptySet()) }
                    val second = async { ScheduleDetailsLoader(rpc.reader).load(secondIds, emptySet()) }
                    val initial = List(2) { rpc.courseCalls.receive() }
                    initial.forEach { it.succeed() }
                    repeat(4) { rpc.courseCalls.receive().succeed() }
                    assertEquals(firstIds, first.await().courses.keys)
                    assertEquals(secondIds, second.await().courses.keys)
                    assertEquals(2, rpc.maxActiveCourses.get())
                }
            }
        }

    @Test
    fun `external cancellation reaches grpc and releases permit for next load`() =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture(concurrency = 1, rpcTimeoutMillis = 60_000).use { rpc ->
                    val load = async { ScheduleDetailsLoader(rpc.reader).load(List(2) { UUID.randomUUID() }.toSet(), setOf(UUID.randomUUID())) }
                    val course = rpc.courseCalls.receive()
                    val accounts = rpc.accountCalls.receive()
                    load.cancelAndJoin()
                    course.cancelled.await()
                    accounts.cancelled.await()
                    assertFailsWith<CancellationException> { load.await() }
                    assertTrue(rpc.courseCalls.tryReceive().isFailure)
                    val nextId = UUID.randomUUID()
                    val next = async { ScheduleDetailsLoader(rpc.reader).load(setOf(nextId), emptySet()) }
                    rpc.courseCalls.receive().succeed()
                    assertEquals(setOf(nextId), next.await().courses.keys)
                }
            }
        }

    @Test
    fun `overall timeout includes semaphore queue and does not cancel another request`(): Unit =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture(concurrency = 1, rpcTimeoutMillis = 5_000).use { rpc ->
                    supervisorScope {
                        val occupying = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        val firstCall = rpc.courseCalls.receive()
                        val queued = async { ScheduleDetailsLoader(rpc.reader, timeoutMillis = 100).load(setOf(UUID.randomUUID()), emptySet()) }
                        val failure = assertFailsWith<DependencyException> { queued.await() }
                        assertTrue(failure.timedOut)
                        assertTrue(rpc.courseCalls.tryReceive().isFailure)
                        assertTrue(!firstCall.cancelled.isCompleted)
                        firstCall.succeed()
                        occupying.await()
                        val next = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        rpc.courseCalls.receive().succeed()
                        next.await()
                    }
                }
            }
        }

    @Test
    fun `unavailable retries only once and keeps original deadline`() =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture().use { rpc ->
                    supervisorScope {
                        // Warm up the channel before comparing server-observed absolute deadlines.
                        val warmup = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        rpc.courseCalls.receive().succeed()
                        warmup.await()
                        val load = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        val first = rpc.courseCalls.receive()
                        delay(200) // Deliberately consume part of the one logical read budget.
                        first.fail(Status.UNAVAILABLE)
                        val retry = rpc.courseCalls.receive()
                        assertEquals(first.id, retry.id)
                        assertTrue(retry.deadlineNanos <= first.deadlineNanos + TimeUnit.MILLISECONDS.toNanos(50))
                        retry.fail(Status.UNAVAILABLE)
                        assertTrue(!assertFailsWith<DependencyException> { load.await() }.timedOut)
                        assertTrue(rpc.courseCalls.tryReceive().isFailure)
                    }
                }
            }
        }

    @Test
    fun `retry can succeed and rpc deadline cancels a stalled call without retry`() =
        runBlocking {
            withTimeout(10_000) {
                ScheduleRpcFixture(rpcTimeoutMillis = 600).use { rpc ->
                    supervisorScope {
                        val success = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        rpc.courseCalls.receive().fail(Status.UNAVAILABLE)
                        val retry = rpc.courseCalls.receive()
                        retry.succeed()
                        assertEquals(retry.id, success.await()?.id)
                        val stalled = async { rpc.reader.findCourse(UUID.randomUUID()) }
                        val call = rpc.courseCalls.receive()
                        assertTrue(assertFailsWith<DependencyException> { stalled.await() }.timedOut)
                        call.cancelled.await()
                        assertTrue(rpc.courseCalls.tryReceive().isFailure)
                    }
                }
            }
        }
}
