package urokplan.client.assignments

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Instant
import androidx.compose.ui.Modifier
import urokplan.client.auth.Account
import urokplan.client.components.BackGuard
import urokplan.client.components.ConfirmButton
import urokplan.client.components.Field
import urokplan.client.components.InfoCard
import urokplan.client.components.Screen
import urokplan.client.components.localTime
import urokplan.client.components.statusLabel

@Composable
fun AssignmentListScreen(model: AssignmentModel, open: (String) -> Unit) {
    val state by model.state.collectAsState()
    val items by model.items.collectAsState()
    LaunchedEffect(Unit) { model.reload() }
    Screen("Домашние задания", state, refresh = model::reload) {
        if (items.isEmpty() && !state.loading) Text("Заданий пока нет. Преподаватель выдаёт задание из карточки занятия.")
        items.forEach { item -> InfoCard(item.text.take(120), { open(item.id) }) {
            Text(item.deadline?.let { "Сдать до ${localTime(it)}" } ?: "Без срока сдачи")
            if (item.overdue) Text("Срок сдачи прошёл", color = MaterialTheme.colorScheme.error)
        } }
    }
}

@Composable
fun CreateAssignmentScreen(model: AssignmentModel, lesson: String, back: () -> Unit, done: (String) -> Unit) {
    val state by model.state.collectAsState()
    val currentLesson by model.lesson.collectAsState()
    val now by produceState(Clock.System.now()) {
        while (true) { delay(1000); value = Clock.System.now() }
    }
    val canCreate = currentLesson?.let { it.status != "CANCELLED" && Instant.parse(it.endsAt) > now } == true
    LaunchedEffect(lesson) { model.prepare(lesson) }
    Screen("Выдать домашнее задание", state, back, { model.prepare(lesson) }) {
        currentLesson?.let { Text("${it.courseTitle} · ${localTime(it.startsAt)}") }
        if (currentLesson != null && !canCreate) Text("Занятие завершено или отменено. Выдать новое домашнее задание нельзя.", color = MaterialTheme.colorScheme.error)
        Field(model, "text", "Задание", multiline = true)
        Field(model, "links", "Ссылки · каждая с новой строки", multiline = true)
        Field(model, "deadline", "Срок · ГГГГ-ММ-ДД ЧЧ:ММ · необязательно")
        Button(onClick = { model.create(lesson, done) }, enabled = !state.loading && !state.submitting && !state.uncertain && canCreate) { Text("Выдать задание") }
    }
}

@Composable
fun AssignmentScreen(model: AssignmentModel, draftModel: DraftModel, id: String, account: Account, openLesson: (String) -> Unit, back: () -> Unit) {
    val state by model.state.collectAsState()
    val assignment by model.current.collectAsState()
    val lesson by model.lesson.collectAsState()
    val draft by draftModel.draft.collectAsState()
    val sending by draftModel.state.collectAsState()
    var pendingNavigation by remember { mutableStateOf<(() -> Unit)?>(null) }
    val requestNavigation: (() -> Unit) -> Unit = { action ->
        if (!sending.submitting) {
            if (draft.dirty || draft.saving) pendingNavigation = action else action()
        }
    }
    val leave = { requestNavigation(back) }
    BackGuard(draft.dirty || draft.saving || sending.submitting) { if (!sending.submitting) leave() }
    LaunchedEffect(id) { model.details(id) }
    LaunchedEffect(assignment) { assignment?.let(draftModel::initialize) }
    Screen("Домашнее задание", if (sending.submitting || sending.error != null) sending else state, leave, { model.details(id) }) {
        assignment?.let { current ->
            InfoCard("Задание к занятию") {
                lesson?.let { related ->
                    Text(related.courseTitle)
                    Text("${localTime(related.startsAt)} — ${localTime(related.endsAt).takeLast(5)}")
                    if (related.status == "CANCELLED") Text(statusLabel(related.status))
                }
                TextButton(onClick = { requestNavigation { openLesson(current.lessonId) } }, enabled = !sending.submitting) { Text("Открыть занятие →") }
            }
            Text(current.text, style = MaterialTheme.typography.titleLarge)
            current.links.forEach { Text(it) }
            Text(current.deadline?.let { "Сдать до ${localTime(it)}" } ?: "Без срока сдачи")
            current.students.forEach { student ->
                Text(student.studentDisplayName, style = MaterialTheme.typography.titleMedium)
                student.submissions.sortedBy { it.attemptNumber }.forEach { submission -> InfoCard("Попытка ${submission.attemptNumber} · ${statusLabel(submission.status)}") {
                    submission.text?.let { Text(it) }
                    submission.links.forEach { Text(it) }
                    submission.reviewComment?.let { Text("Комментарий: $it") }
                    submission.score?.let { Text("Оценка: $it / 10") }
                    if (account.teacher && submission.status == "SUBMITTED") {
                        Field(model, "score", "Оценка · 0–10")
                        Field(model, "comment", "Комментарий к проверке", multiline = true)
                        ConfirmButton("Принять работу", "Сохранить оценку и принять эту попытку?", !state.submitting && !state.uncertain) { model.review(id, submission.id, true) }
                        ConfirmButton("Вернуть на доработку", "Сохранить комментарий и вернуть работу ученику?", !state.submitting && !state.uncertain) { model.review(id, submission.id, false) }
                    }
                } }
            }
            val own = current.students.firstOrNull { it.studentPublicId == account.publicId }
            val last = own?.submissions?.maxByOrNull { it.attemptNumber }
            if (own != null && (last == null || last.status in listOf("DRAFT", "REVISION_REQUESTED"))) {
                Text("Ваш ответ", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(draft.text, { draftModel.edit(text = it) }, Modifier.fillMaxWidth(), label = { Text("Ответ") }, minLines = 4, enabled = !sending.submitting)
                OutlinedTextField(draft.links, { draftModel.edit(links = it) }, Modifier.fillMaxWidth(), label = { Text("Ссылки · каждая с новой строки") }, minLines = 2, enabled = !sending.submitting)
                Text(draft.message, color = if (draft.paused) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                if (draft.paused) {
                    Button(onClick = draftModel::checkSaved, enabled = !sending.loading && !draft.saving) { Text("Проверить сохранение") }
                    Button(onClick = draftModel::saveExplicitly, enabled = !sending.loading && !draft.saving) { Text("Сохранить текущий ответ") }
                }
                ConfirmButton("Отправить на проверку", "После отправки эта попытка недоступна для редактирования. Отправить актуальный ответ?", !sending.submitting && !draft.paused && !sending.uncertain) {
                    draftModel.send { model.details(id) }
                }
            }
        }
    }
    if (pendingNavigation != null) AlertDialog(
        onDismissRequest = { pendingNavigation = null }, title = { Text("Ответ ещё не сохранён") },
        text = { Text("Дождитесь сохранения или сохраните ответ перед выходом. При выходе без сохранения последние изменения будут потеряны.") },
        confirmButton = { TextButton(onClick = { pendingNavigation = null; draftModel.saveExplicitly() }, enabled = !draft.saving) { Text("Сохранить и остаться") } },
        dismissButton = { TextButton(onClick = {
            draftModel.cancelPendingSave()
            val action = pendingNavigation
            pendingNavigation = null
            action?.invoke()
        }, enabled = !draft.saving) { Text("Выйти без сохранения") } },
    )
}
