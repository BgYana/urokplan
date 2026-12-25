package urokplan.client.schedule

import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant
import urokplan.client.components.FormModel
import urokplan.client.components.dateText
import urokplan.client.components.parseDate
import urokplan.client.courses.Course
import urokplan.client.courses.CourseRepository
import urokplan.client.courses.Enrollment
import urokplan.client.assignments.Assignment
import urokplan.client.assignments.AssignmentRepository

class ScheduleModel(
    private val repository: ScheduleRepository,
    private val coursesRepository: CourseRepository,
    private val assignmentsRepository: AssignmentRepository,
) : FormModel() {
    val lessons = MutableStateFlow<List<Lesson>>(emptyList())
    val lesson = MutableStateFlow<Lesson?>(null)
    val courses = MutableStateFlow<List<Course>>(emptyList())
    val enrollments = MutableStateFlow<List<Enrollment>>(emptyList())
    val assignments = MutableStateFlow<List<Assignment>>(emptyList())
    init { edit("date", Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date.toString()) }
    fun reload() {
        val date = runCatching { LocalDate.parse(value("date")) }.getOrNull()
        if (!validate("date" to if (date != null) null else "Дата в формате ГГГГ-ММ-ДД")) return
        load {
            val zone = TimeZone.currentSystemDefault()
            lessons.value = repository.list(date!!.atStartOfDayIn(zone).toString(), date.plus(1, DateTimeUnit.DAY).atStartOfDayIn(zone).toString()).sortedBy { it.startsAt }
        }
    }
    fun move(days: Int) {
        val date = runCatching { LocalDate.parse(value("date")) }.getOrNull() ?: return
        selectDate(date.plus(days, DateTimeUnit.DAY))
    }
    fun selectDate(date: LocalDate) {
        if (state.value.loading) return
        edit("date", date.toString())
        reload()
    }
    fun today() = selectDate(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date)
    fun prepare() {
        if ("lessonDate" !in fields.value) edit("lessonDate", dateText(Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date))
        load { courses.value = coursesRepository.list().filter { it.format == "INDIVIDUAL" } }
    }
    fun selectCourse(id: String) {
        edit("course", id); edit("student", "")
        load { enrollments.value = coursesRepository.enrollments(id).filter { it.status == "ACTIVE" } }
    }
    fun details(id: String) = load {
        lesson.value = repository.get(id)
        courses.value = listOf(coursesRepository.get(lesson.value!!.courseId))
        if ("lessonDate" !in fields.value) {
            val start = Instant.parse(lesson.value!!.startsAt).toLocalDateTime(TimeZone.currentSystemDefault())
            edit("lessonDate", dateText(start.date))
            edit("hour", start.hour.toString().padStart(2, '0'))
            edit("minute", start.minute.toString().padStart(2, '0'))
        }
        if (value("duration").isEmpty()) {
            val current = lesson.value!!
            val minutes = (Instant.parse(current.endsAt) - Instant.parse(current.startsAt)).inWholeMinutes
            edit("duration", minutes.toString())
        }
        assignments.value = assignmentsRepository.list(id)
    }
    fun save(existingId: String?, done: (String) -> Unit) {
        val date = parseDate(value("lessonDate"))
        val hour = value("hour").takeIf { it.length == 2 }?.toIntOrNull()?.takeIf { it in 0..23 }
        val minute = value("minute").takeIf { it.length == 2 }?.toIntOrNull()?.takeIf { it in 0..59 }
        val starts = if (date != null && hour != null && minute != null) LocalDateTime(date, LocalTime(hour, minute)).toInstant(TimeZone.currentSystemDefault()) else null
        val duration = value("duration").toIntOrNull()
        if (!validate(
                "lessonDate" to if (date != null) null else "Укажите существующую дату: ДД.ММ.ГГГГ",
                "hour" to if (hour != null) null else "От 00 до 23",
                "minute" to if (minute != null) null else "От 00 до 59",
                "time" to if (starts == null || starts > Clock.System.now()) null else "Выберите дату и время в будущем",
                "duration" to if (duration != null && duration in 1..1440) null else "От 1 до 1440 минут",
                "course" to if (existingId != null || value("course").isNotEmpty()) null else "Выберите курс",
                "student" to if (existingId != null || value("student").isNotEmpty()) null else "Выберите ученика",
            )) return
        submit("Занятие сохранено") {
            val result = if (existingId == null) repository.create(value("course"), value("student"), starts.toString(), duration!!)
                else repository.reschedule(existingId, starts.toString(), duration!!)
            lesson.value = result; done(result.id)
        }
    }
    fun cancel(id: String) = submit("Занятие отменено") {
        repository.cancel(id); refreshAfterChange { lesson.value = repository.get(id) }
    }
    fun attendance(id: String, student: String, status: String) = submit("Посещаемость сохранена. Финансовая сводка доступна в курсе.") {
        repository.attendance(id, student, status); refreshAfterChange { lesson.value = repository.get(id) }
    }
}
