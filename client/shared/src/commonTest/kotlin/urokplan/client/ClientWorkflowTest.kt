package urokplan.client

import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockRequestHandler
import io.ktor.client.engine.mock.respond
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.http.content.OutgoingContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import urokplan.client.assignments.Assignment
import urokplan.client.assignments.AssignmentRepository
import urokplan.client.assignments.AssignmentStudent
import urokplan.client.assignments.DraftModel
import urokplan.client.connections.ConnectionRepository
import urokplan.client.courses.CourseModel
import urokplan.client.courses.CourseRepository
import urokplan.client.network.Api
import urokplan.client.payments.PaymentModel
import urokplan.client.payments.PaymentRepository
import urokplan.client.schedule.ScheduleModel
import urokplan.client.schedule.ScheduleRepository
import urokplan.client.components.dateText
import urokplan.client.components.parseDate
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.assertNull

@OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
class ClientWorkflowTest {
    private val dispatcher = StandardTestDispatcher()
    private val jsonHeaders = headersOf("Content-Type", ContentType.Application.Json.toString())
    private val submission = """{"id":"attempt","attemptNumber":1,"text":"Answer","links":[],"status":"DRAFT","reviewComment":null,"score":null}"""

    private fun engine(handler: MockRequestHandler) = MockEngine.create {
        dispatcher = this@ClientWorkflowTest.dispatcher
        addHandler(handler)
    }

    private class MemorySettings : Settings {
        override val defaultServer = "http://localhost"
        val values = mutableMapOf<String, String>()
        override fun get(key: String) = values[key]
        override fun put(key: String, value: String?) { if (value == null) values.remove(key) else values[key] = value }
    }

    @BeforeTest
    fun mainDispatcher() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun resetDispatcher() = Dispatchers.resetMain()

    @Test
    fun rescheduleAcceptsServerArrayAndUpdatesLessonCard() = runTest(dispatcher) {
        val startsAt = "2099-12-22T13:15:00Z"
        var requests = 0
        val api = Api(engine { request ->
            requests++
            assertEquals("PATCH", request.method.value)
            assertEquals("/api/lessons/lesson/schedule", request.url.encodedPath)
            val body = Json.parseToJsonElement((request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()).jsonObject
            assertEquals(startsAt, body.getValue("startsAt").jsonPrimitive.content)
            assertEquals("THIS", body.getValue("scope").jsonPrimitive.content)
            respond("""[{"id":"lesson","courseId":"course","courseTitle":"Математика","startsAt":"$startsAt","endsAt":"2099-12-22T14:15:00Z","status":"SCHEDULED","participants":[]}]""", headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = ScheduleModel(ScheduleRepository(api), CourseRepository(api), AssignmentRepository(api))
            val localStart = Instant.parse(startsAt).toLocalDateTime(TimeZone.currentSystemDefault())
            model.edit("lessonDate", dateText(localStart.date))
            model.edit("hour", localStart.hour.toString().padStart(2, '0'))
            model.edit("minute", localStart.minute.toString().padStart(2, '0'))
            model.edit("duration", "60")
            var updatedId: String? = null
            model.save("lesson") { updatedId = it }
            advanceUntilIdle()
            assertNull(model.state.value.error)
            assertEquals("lesson", updatedId)
            assertEquals(startsAt, model.lesson.value?.startsAt)
            assertEquals("Занятие сохранено", model.state.value.notice)
            assertEquals(1, requests)
        } finally { api.close() }
    }

    @Test
    fun invalidDateAndTimeDoNotSendReschedule() = runTest(dispatcher) {
        var requests = 0
        val api = Api(engine { requests++; respond("[]", headers = jsonHeaders) }).apply { server = "http://localhost" }
        try {
            val model = ScheduleModel(ScheduleRepository(api), CourseRepository(api), AssignmentRepository(api))
            model.edit("lessonDate", "31.02.2099")
            model.edit("hour", "16")
            model.edit("minute", "75")
            model.edit("duration", "60")
            model.save("lesson") {}
            advanceUntilIdle()
            assertEquals(0, requests)
            assertTrue("lessonDate" in model.fieldErrors.value)
            assertTrue("minute" in model.fieldErrors.value)
        } finally { api.close() }
    }

    @Test
    fun dottedDateEntryValidatesCalendarDates() {
        assertEquals(LocalDate(2028, 2, 29), parseDate("29.02.2028"))
        assertEquals("29.02.2028", dateText(LocalDate(2028, 2, 29)))
        assertNull(parseDate("29.02.2027"))
        assertNull(parseDate("31.04.2028"))
        assertNull(parseDate("2028-02-29"))
    }

    @Test
    fun unreadableSuccessfulWriteDoesNotExposeJsonOrAllowDuplicate() = runTest(dispatcher) {
        var requests = 0
        val api = Api(engine {
            requests++
            respond("""{"internal":"raw server details"}""", headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = CourseModel(CourseRepository(api), ConnectionRepository(api))
            model.edit("title", "Математика"); model.edit("subject", "Алгебра")
            model.create {}
            advanceUntilIdle()
            assertTrue(model.state.value.uncertain)
            assertFalse(model.state.value.error.orEmpty().contains("raw server details"))
            assertFalse(model.state.value.error.orEmpty().contains("Json"))
            assertEquals("Математика", model.value("title"))
            model.create {}
            advanceUntilIdle()
            assertEquals(1, requests)
        } finally { api.close() }
    }

    @Test
    fun duplicateSubmissionAndUnknownResultKeepForm() = runTest(dispatcher) {
        var requests = 0
        val api = Api(engine {
            requests++
            delay(1000)
            respond("""{"code":"dependency_unavailable"}""", HttpStatusCode.ServiceUnavailable, jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = CourseModel(CourseRepository(api), ConnectionRepository(api))
            model.edit("title", "Математика"); model.edit("subject", "Алгебра")
            model.create {}; model.create {}
            advanceUntilIdle()
            assertEquals(1, requests)
            assertEquals("Математика", model.value("title"))
            assertTrue(model.state.value.uncertain)
            model.create {}
            advanceUntilIdle()
            assertEquals(1, requests)
        } finally { api.close() }
    }

    @Test
    fun autosaveDebouncesAndSerializesEditsDuringRequest() = runTest(dispatcher) {
        val saved = mutableListOf<String>()
        var active = 0
        var maxActive = 0
        val api = Api(engine { request ->
            active++; maxActive = maxOf(active, maxActive)
            val body = (request.body as OutgoingContent.ByteArrayContent).bytes().decodeToString()
            saved += Json.parseToJsonElement(body).jsonObject.getValue("text").jsonPrimitive.content
            delay(3000)
            active--
            respond(submission, headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = DraftModel(AssignmentRepository(api), "task", "student")
            model.edit(text = "A")
            advanceTimeBy(1500)
            model.edit(text = "Answer")
            advanceTimeBy(1999); runCurrent()
            assertTrue(saved.isEmpty())
            advanceTimeBy(1); runCurrent()
            assertEquals(listOf("Answer"), saved)
            model.edit(text = "New answer")
            advanceUntilIdle()
            assertEquals(listOf("Answer", "New answer"), saved)
            assertEquals(1, maxActive)
            assertFalse(model.draft.value.dirty)
        } finally { api.close() }
    }

    @Test
    fun submitFlushesLatestDraftBeforeSending() = runTest(dispatcher) {
        val paths = mutableListOf<String>()
        val api = Api(engine { request ->
            paths += request.url.encodedPath
            respond(submission, headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = DraftModel(AssignmentRepository(api), "task", "student")
            model.initialize(Assignment("task", "lesson", "Task", emptyList(), null, false, listOf(AssignmentStudent("student", "Student", emptyList()))))
            model.edit(text = "Latest answer")
            var sent = false
            model.send { sent = true }
            advanceUntilIdle()
            assertEquals(listOf("/api/assignments/task/submissions/draft", "/api/assignments/task/submissions"), paths)
            assertTrue(sent)
            assertFalse(model.draft.value.dirty)
        } finally { api.close() }
    }

    @Test
    fun pageRefreshUpdatesAllPaymentsOnceWithoutStartingPolling() = runTest(dispatcher) {
        val settings = MemorySettings()
        settings.put("payment:http://localhost:student:course:student", "p2")
        var refreshes = 0
        var confirmed = false
        val api = Api(engine { request ->
            assertTrue(request.url.encodedPath.endsWith("payment-summary"))
            refreshes++
            delay(1000)
            respond("""{"availableUnits":0,"charges":[],"payments":[{"id":"p1","units":1,"amountMinor":100000,"status":"${if (confirmed) "SUCCEEDED" else "PENDING"}"},{"id":"p2","units":2,"amountMinor":200000,"status":"PENDING"}],"futureCoveredLessonIds":[]}""", headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = PaymentModel(PaymentRepository(api), settings, api.server, "student", "course", "student")
            model.reload(); advanceUntilIdle()
            assertEquals(1, refreshes)
            assertFalse(model.watching.value)
            assertEquals(listOf("p1", "p2"), model.summary.value!!.payments.map { it.id })
            advanceTimeBy(60000); runCurrent()
            assertEquals(1, refreshes)

            confirmed = true
            model.reload(); runCurrent()
            assertTrue(model.state.value.loading)
            model.reload()
            advanceUntilIdle()
            assertFalse(model.state.value.loading)
            assertEquals(listOf("SUCCEEDED", "PENDING"), model.summary.value!!.payments.map { it.status })
            assertEquals(2, refreshes)
            advanceTimeBy(60000); runCurrent()
            assertEquals(2, refreshes)
            assertFalse(model.watching.value)
        } finally { api.close() }
    }

    @Test
    fun pollingEndsOnSuccessAndWaitingLimitIsNotBankFailure() = runTest(dispatcher) {
        var paid = false
        var checks = 0
        val settings = MemorySettings()
        val api = Api(engine { request ->
            val response = if (request.url.encodedPath.endsWith("payment-summary")) {
                """{"availableUnits":2,"charges":[],"payments":[{"id":"payment","units":2,"amountMinor":200000,"status":"${if (paid) "SUCCEEDED" else "PENDING"}"}],"futureCoveredLessonIds":[]}"""
            } else {
                checks++
                """{"id":"payment","units":2,"amountMinor":200000,"status":"${if (paid) "SUCCEEDED" else "PENDING"}"}"""
            }
            respond(response, headers = jsonHeaders)
        }).apply { server = "http://localhost" }
        try {
            val model = PaymentModel(PaymentRepository(api), settings, api.server, "student", "course", "student")
            model.reload(); advanceUntilIdle()
            model.startWatching(); advanceUntilIdle()
            assertEquals("PENDING", model.payment.value?.status)
            assertFalse(model.watching.value)
            assertTrue(checks in 29..30)
            val checksBeforeSuccess = checks
            paid = true
            model.startWatching(); advanceUntilIdle()
            assertEquals("SUCCEEDED", model.payment.value?.status)
            assertFalse(model.watching.value)
            assertEquals(checksBeforeSuccess + 1, checks)
            assertTrue(settings.values.isEmpty())
        } finally { api.close() }
    }
}
