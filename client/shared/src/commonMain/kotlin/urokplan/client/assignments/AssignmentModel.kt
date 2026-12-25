package urokplan.client.assignments

import kotlinx.coroutines.flow.MutableStateFlow
import urokplan.client.components.FormModel
import urokplan.client.components.links
import urokplan.client.components.parseTime
import urokplan.client.components.validLinks
import urokplan.client.schedule.Lesson
import urokplan.client.schedule.ScheduleRepository

class AssignmentModel(private val repository: AssignmentRepository, private val schedule: ScheduleRepository) : FormModel() {
    val items = MutableStateFlow<List<Assignment>>(emptyList())
    val current = MutableStateFlow<Assignment?>(null)
    val lesson = MutableStateFlow<Lesson?>(null)
    fun reload() = load { items.value = repository.list() }
    fun details(id: String) = load {
        val assignment = repository.get(id)
        current.value = assignment
        lesson.value = schedule.get(assignment.lessonId)
    }
    fun prepare(lessonId: String) = load { lesson.value = schedule.get(lessonId) }
    fun create(lessonId: String, done: (String) -> Unit) {
        if (!validate(
                "text" to if (value("text").isNotBlank()) null else "Введите текст задания",
                "links" to if (validLinks(value("links"))) null else "Каждая ссылка должна начинаться с http:// или https://",
                "deadline" to if (value("deadline").isBlank() || parseTime(value("deadline")) != null) null else "Дата и время: ГГГГ-ММ-ДД ЧЧ:ММ",
            ) || lesson.value == null) return
        submit("Задание выдано") {
            done(repository.create(lessonId, lesson.value!!.participants.map { it.student.publicId }, value("text").trim(), links(value("links")), parseTime(value("deadline"))?.toString()).id)
        }
    }
    fun review(assignment: String, submission: String, accepted: Boolean) {
        val score = value("score").toIntOrNull()
        if (!validate("score" to if (score != null && score in 0..10) null else "Целая оценка от 0 до 10", "comment" to if (value("comment").isNotBlank()) null else "Напишите комментарий")) return
        submit("Проверка сохранена") {
            repository.review(submission, if (accepted) "ACCEPTED" else "REVISION_REQUESTED", score!!, value("comment").trim())
            refreshAfterChange { current.value = repository.get(assignment) }
        }
    }
}
