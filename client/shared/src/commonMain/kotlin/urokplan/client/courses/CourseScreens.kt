package urokplan.client.courses

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import urokplan.client.auth.Account
import urokplan.client.components.Field
import urokplan.client.components.FormChoice
import urokplan.client.components.InfoCard
import urokplan.client.components.Screen
import urokplan.client.components.money

@Composable
fun CourseListScreen(model: CourseModel, account: Account, open: (String) -> Unit, create: () -> Unit) {
    val state by model.state.collectAsState()
    val courses by model.courses.collectAsState()
    LaunchedEffect(Unit) { model.reload() }
    Screen("Курсы", state, refresh = model::reload) {
        if (account.teacher) Button(onClick = create) { Text("Создать курс") }
        if (!state.loading && courses.isEmpty()) Text("Курсов пока нет. Преподаватель создаёт курс и добавляет ученика после подтверждения связи.")
        courses.forEach { course -> InfoCard(course.title, { open(course.id) }) {
            Text(course.subject)
            Text("Преподаватель: ${course.teacher.displayName}")
        } }
    }
}

@Composable
fun CreateCourseScreen(model: CourseModel, back: () -> Unit, done: (String) -> Unit) {
    val state by model.state.collectAsState()
    Screen("Новый индивидуальный курс", state, back) {
        Field(model, "title", "Название курса")
        Field(model, "subject", "Предмет")
        Button(onClick = { model.create(done) }, enabled = !state.submitting && !state.uncertain) { Text("Создать курс") }
    }
}

@Composable
fun CourseDetailScreen(model: CourseModel, id: String, account: Account, back: () -> Unit, payment: (String) -> Unit) {
    val state by model.state.collectAsState()
    val course by model.course.collectAsState()
    val enrollments by model.enrollments.collectAsState()
    val connections by model.connections.collectAsState()
    LaunchedEffect(id) { model.details(id) }
    Screen(course?.title ?: "Курс", state, back, { model.details(id) }) {
        course?.let { current ->
            Text("${current.subject} · ${current.teacher.displayName}")
            if (enrollments.isEmpty()) Text("Ученики ещё не добавлены")
            enrollments.forEach { enrollment -> InfoCard(enrollment.student.displayName) {
                Text("Стоимость занятия: ${money(enrollment.priceMinor)}")
                if (enrollment.status == "ACTIVE") Button(onClick = { payment(enrollment.student.publicId) }) {
                    Text(if (account.publicId == enrollment.student.publicId) "Баланс и оплата" else "Финансовая сводка")
                }
            } }
            if (current.teacher.publicId == account.publicId) {
                Text("Добавить ученика")
                FormChoice(model, "student", "Подтверждённая учебная связь", connections.filter { it.owner.publicId == account.publicId }.map { it.student.publicId to it.student.displayName })
                Field(model, "price", "Цена занятия, ₽")
                Button(onClick = { model.enroll(id) }, enabled = !state.submitting && !state.loading && !state.uncertain) { Text("Добавить ученика на курс") }
            }
        }
    }
}
