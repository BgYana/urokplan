package urokplan.client.courses

import kotlinx.coroutines.flow.MutableStateFlow
import urokplan.client.components.FormModel
import urokplan.client.components.parseMoney
import urokplan.client.connections.Connection
import urokplan.client.connections.ConnectionRepository

class CourseModel(private val repository: CourseRepository, private val relationships: ConnectionRepository) : FormModel() {
    val courses = MutableStateFlow<List<Course>>(emptyList())
    val course = MutableStateFlow<Course?>(null)
    val enrollments = MutableStateFlow<List<Enrollment>>(emptyList())
    val connections = MutableStateFlow<List<Connection>>(emptyList())
    fun reload() = load { courses.value = repository.list() }
    fun details(id: String) = load { refresh(id) }
    private suspend fun refresh(id: String) {
        course.value = repository.get(id)
        enrollments.value = repository.enrollments(id)
        connections.value = relationships.connections().filter { it.status == "ACTIVE" }
    }
    fun create(done: (String) -> Unit) {
        if (!validate(
                "title" to if (value("title").trim().isNotEmpty()) null else "Введите название курса",
                "subject" to if (value("subject").trim().isNotEmpty()) null else "Введите предмет",
            )) return
        submit("Курс создан") { done(repository.create(value("title").trim(), value("subject").trim()).id) }
    }
    fun enroll(id: String) {
        val price = parseMoney(value("price"))
        if (!validate("student" to if (value("student").isNotBlank()) null else "Выберите ученика", "price" to if (price != null && price > 0) null else "Введите положительную сумму в рублях, например 1000,00")) return
        submit("Ученик добавлен на курс") {
            repository.enroll(id, value("student"), price!!)
            refreshAfterChange { refresh(id) }
        }
    }
}
